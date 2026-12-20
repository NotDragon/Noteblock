"""Private Vercel API for optional CAS and DOCX conversion.

The Android calculator's local arithmetic path never calls this service.
"""

import ast
import hmac
import json
import os
import re
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
import sympy as sp

app = FastAPI(docs_url=None, redoc_url=None)

SYMBOLS = {name: sp.Symbol(name) for name in ("x", "y", "z", "t")}
CONSTANTS = {**SYMBOLS, "pi": sp.pi, "e": sp.E, "i": sp.I}
FUNCTIONS = {
    "sin": sp.sin, "cos": sp.cos, "tan": sp.tan, "asin": sp.asin,
    "acos": sp.acos, "atan": sp.atan, "sqrt": sp.sqrt, "log": sp.log,
    "exp": sp.exp, "abs": sp.Abs,
}


def authorize(token: str | None) -> None:
    expected = os.environ.get("NOTE_API_TOKEN", "")
    if not expected:
        raise HTTPException(503, "NOTE_API_TOKEN is not configured")
    if not token or not hmac.compare_digest(token, expected):
        raise HTTPException(401, "Invalid service token")


def expression(source: str):
    if not source or len(source) > 400:
        raise ValueError("Expression must contain 1–400 characters")
    tree = ast.parse(source.replace("^", "**"), mode="eval")
    if sum(1 for _ in ast.walk(tree)) > 120:
        raise ValueError("Expression is too complex")

    def visit(node):
        if isinstance(node, ast.Constant) and type(node.value) is int:
            return sp.Integer(node.value)
        if isinstance(node, ast.Constant) and type(node.value) is float:
            return sp.Rational(str(node.value))
        if isinstance(node, ast.Name) and node.id in CONSTANTS:
            return CONSTANTS[node.id]
        if isinstance(node, ast.UnaryOp) and isinstance(node.op, (ast.UAdd, ast.USub)):
            value = visit(node.operand)
            return value if isinstance(node.op, ast.UAdd) else -value
        if isinstance(node, ast.BinOp):
            left, right = visit(node.left), visit(node.right)
            if isinstance(node.op, ast.Add): return left + right
            if isinstance(node.op, ast.Sub): return left - right
            if isinstance(node.op, ast.Mult): return left * right
            if isinstance(node.op, ast.Div): return left / right
            if isinstance(node.op, ast.Pow):
                if not right.is_number or abs(float(right)) > 100:
                    raise ValueError("Exponent is too large")
                return left ** right
        if isinstance(node, ast.Call) and isinstance(node.func, ast.Name):
            function = FUNCTIONS.get(node.func.id)
            if function is not None and not node.keywords and len(node.args) == 1:
                return function(visit(node.args[0]))
        raise ValueError("Unsupported expression syntax")

    return visit(tree.body)


class Calculation(BaseModel):
    expression: str = Field(max_length=400)
    operation: str = "simplify"
    variable: str = "x"
    lower: str | None = None
    upper: str | None = None


@app.post("/api/calculate")
def calculate(request: Calculation, x_noteblock_token: str | None = Header(default=None)):
    authorize(x_noteblock_token)
    variable = SYMBOLS.get(request.variable)
    if variable is None:
        raise HTTPException(400, "Unsupported variable")
    try:
        source = request.expression
        if request.operation == "solve" and "=" in source:
            left, right = source.split("=", 1)
            value = expression(left) - expression(right)
        else:
            value = expression(source)
        match request.operation:
            case "simplify": result = sp.simplify(value)
            case "expand": result = sp.expand(value)
            case "factor": result = sp.factor(value)
            case "solve": result = sp.solve(value, variable)
            case "differentiate": result = sp.diff(value, variable)
            case "integrate":
                if request.lower is not None and request.upper is not None:
                    result = sp.integrate(value, (variable, expression(request.lower), expression(request.upper)))
                else:
                    result = sp.integrate(value, variable)
            case "numerical": result = sp.N(value, 14)
            case _: raise ValueError("Unsupported operation")
        if isinstance(result, list):
            exact = ", ".join(map(str, result)) or "No solutions"
            latex = ",\\;".join(sp.latex(item) for item in result) or r"\\varnothing"
            numerical = ", ".join(str(sp.N(item, 12)) for item in result)
        else:
            exact, latex, numerical = str(result), sp.latex(result), str(sp.N(result, 12))
        return {"status": "success", "exact": exact, "numerical": numerical, "latex": latex}
    except (ValueError, SyntaxError, TypeError, ZeroDivisionError, OverflowError) as error:
        raise HTTPException(400, str(error)) from error


def cloudconvert(method: str, path: str, body: dict | None = None) -> dict:
    key = os.environ.get("CLOUDCONVERT_API_KEY", "")
    if not key:
        raise HTTPException(503, "CLOUDCONVERT_API_KEY is not configured")
    data = json.dumps(body).encode() if body is not None else None
    request = Request("https://api.cloudconvert.com/v2/" + path, data=data, method=method,
                      headers={"Authorization": "Bearer " + key, "Content-Type": "application/json"})
    try:
        with urlopen(request, timeout=20) as response:
            return json.load(response)["data"]
    except HTTPError as error:
        raise HTTPException(502, f"Conversion provider returned HTTP {error.code}") from error
    except (URLError, TimeoutError, ValueError, KeyError) as error:
        raise HTTPException(502, "Conversion provider is unavailable") from error


@app.post("/api/docx/start")
def start_docx(x_noteblock_token: str | None = Header(default=None)):
    authorize(x_noteblock_token)
    job = cloudconvert("POST", "jobs", {"tasks": {
        "upload": {"operation": "import/upload"},
        "convert": {"operation": "convert", "input": "upload", "input_format": "docx", "output_format": "pdf"},
        "export": {"operation": "export/url", "input": "convert"},
    }})
    upload = next((task for task in job.get("tasks", []) if task.get("operation") == "import/upload"), None)
    form = (upload or {}).get("result", {}).get("form")
    if not form or not form.get("url"):
        raise HTTPException(502, "Conversion provider did not return an upload form")
    return {"job_id": job["id"], "upload_url": form["url"],
            "upload_parameters": form.get("parameters", {})}


@app.get("/api/docx/status/{job_id}")
def status_docx(job_id: str, x_noteblock_token: str | None = Header(default=None)):
    authorize(x_noteblock_token)
    if not re.fullmatch(r"[A-Za-z0-9-]{8,80}", job_id):
        raise HTTPException(400, "Invalid job ID")
    job = cloudconvert("GET", "jobs/" + job_id)
    if job.get("status") == "error":
        return {"status": "error", "message": "Conversion failed"}
    export = next((task for task in job.get("tasks", []) if task.get("operation") == "export/url"), None)
    files = (export or {}).get("result", {}).get("files", [])
    url = files[0].get("url") if files else None
    return {"status": "finished" if url else "processing", "pdf_url": url}
