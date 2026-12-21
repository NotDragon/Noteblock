import os
import unittest
from unittest.mock import patch

from fastapi import HTTPException

from app import Calculation, calculate, expression, start_docx, status_docx


class ServiceTests(unittest.TestCase):
    def setUp(self):
        self.token = "test-token-with-at-least-20-chars"
        self.env = patch.dict(os.environ, {"NOTE_API_TOKEN": self.token, "CLOUDCONVERT_API_KEY": "provider-test"})
        self.env.start()

    def tearDown(self):
        self.env.stop()

    def test_algebra(self):
        solved = calculate(Calculation(expression="x^2-5*x+6=0", operation="solve"), self.token)
        self.assertEqual("2, 3", solved["exact"])
        derivative = calculate(Calculation(expression="x^3", operation="differentiate"), self.token)
        self.assertEqual("3*x**2", derivative["exact"])

    def test_simultaneous_equations(self):
        result = calculate(Calculation(expression="x+y=3\nx-y=1", operation="solve_system"), self.token)
        self.assertEqual("x = 2, y = 1", result["exact"])
        self.assertIn("x", result["latex"])
        three = calculate(Calculation(expression="x+y+z=6\nx-y=0\nz=2", operation="solve_system"), self.token)
        self.assertEqual("x = 2, y = 2, z = 2", three["exact"])
        inconsistent = calculate(Calculation(expression="x+y=2\nx+y=3", operation="solve_system"), self.token)
        self.assertEqual("No solutions", inconsistent["exact"])
        with self.assertRaises(HTTPException):
            calculate(Calculation(expression="x+y=3", operation="solve_system"), self.token)

    def test_rejects_code_and_unauthorized_requests(self):
        with self.assertRaises(ValueError):
            expression("__import__('os').system('whoami')")
        with self.assertRaises(HTTPException) as error:
            calculate(Calculation(expression="1+1"), "wrong")
        self.assertEqual(401, error.exception.status_code)

    def test_recognized_aligned_system_from_screenshot(self):
        recognized = "\\begin{aligned}\nx+7&=y-6\\\\\ny^2&=x-5\n\\end{aligned}"
        expected = calculate(Calculation(expression="x+7=y-6\ny^2=x-5", operation="solve_system"), self.token)
        self.assertEqual(2, len(expected["exact"].splitlines()))
        self.assertIn("sqrt(71)*I", expected["exact"])
        for operation in ("solve", "solve_system"):
            for source in (recognized, r"\[" + recognized + r"\]", "x+7=y-6\ny^2=x-5"):
                with self.subTest(operation=operation, source=source):
                    result = calculate(Calculation(expression=source, operation=operation), self.token)
                    self.assertEqual(expected, result)

    def test_equation_row_backslashes_are_removed(self):
        expected = calculate(Calculation(expression="x+7=y-6\ny^2=x-5", operation="solve_system"), self.token)
        for count in range(1, 5):
            source = "x+7=y-6" + "\\" * count + "  \r\ny^2=x-5"
            with self.subTest(backslashes=count):
                result = calculate(Calculation(expression=source, operation="solve"), self.token)
                self.assertEqual(expected, result)

    @patch("app.cloudconvert")
    def test_docx_job_contract(self, provider):
        provider.side_effect = [
            {"id": "job-123456", "tasks": [{"operation": "import/upload", "result": {
                "form": {"url": "https://upload.cloudconvert.com/form", "parameters": {"expires": "1"}}}}]},
            {"status": "finished", "tasks": [{"operation": "export/url", "result": {
                "files": [{"url": "https://storage.cloudconvert.com/output.pdf"}]}}]},
        ]
        started = start_docx(self.token)
        self.assertEqual("job-123456", started["job_id"])
        self.assertEqual({"expires": "1"}, started["upload_parameters"])
        finished = status_docx(started["job_id"], self.token)
        self.assertEqual("finished", finished["status"])


if __name__ == "__main__":
    unittest.main()
