# NoteBlock private service

This FastAPI app is ready to deploy as a separate Vercel project. Set the project **Root Directory** to `noteblock-service`. Vercel detects `app.py` and `requirements.txt` as a Python service.

Set these Vercel environment variables before deployment:

- `NOTE_API_TOKEN`: a random secret of at least 20 characters. Enter the same token in Android Preferences > Advanced math and Word conversion. The token stays encrypted in the tablet's Android Keystore.
- `CLOUDCONVERT_API_KEY`: a CloudConvert API token with `task.write` and `task.read` scopes. It stays on Vercel and is never placed in the Android app.

After deploying, enter the HTTPS deployment URL in the same Android Preferences section. The built-in arithmetic calculator remains offline. **Run advanced** calls the SymPy endpoint for simplify, expand, factor, solve, differentiate and integrate. **Import Word document** uploads the selected DOCX directly to CloudConvert, then imports the resulting PDF through the app's normal PDF flow.

The DOCX upload goes from the tablet to CloudConvert, not through Vercel. This avoids Vercel's default request body limit. The resulting PDF is downloaded to temporary app cache, validated, and removed after import or cancellation. Files sent to CloudConvert are subject to that provider's data handling terms and conversion quota.

Run locally with `python -m pip install -r requirements.txt` and `uvicorn app:app --reload`; Android requires an HTTPS URL, so use a deployed URL for device tests. API routes:

- `POST /api/calculate` with JSON `{"expression":"x^2-5*x+6","operation":"solve"}` and header `X-Noteblock-Token`.
- For simultaneous equations, use `{"expression":"x+y=3\nx-y=1","operation":"solve_system"}`. Enter 2–4 equations separated by newlines or semicolons; the solver accepts variables `x`, `y`, `z`, and `t`.
- `POST /api/docx/start` returns a direct upload form and job ID.
- `GET /api/docx/status/{job_id}` returns processing, finished plus PDF URL, or error.

The service is intentionally not public without `NOTE_API_TOKEN`. Deploy it from your Vercel account after configuring both secrets. Do not commit the secrets.

Handwriting results wrapped in LaTeX `aligned`, `align`, or `cases` environments are accepted for equation systems. `solve` automatically selects the system solver when the input contains multiple equations. Redeploy the service after updating its code to enable these fixes on the tablet.
