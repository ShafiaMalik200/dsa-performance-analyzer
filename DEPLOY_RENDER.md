# Deploying DSA Performance Analyzer to Render

This project can be deployed as a Docker Web Service on Render.

## GitHub
1. Create a new GitHub repository (Private is fine).
2. Upload the contents of this project folder to the repository root (not the outer ZIP folder).
3. Do not upload `out/`, `.git/`, or personal credentials.

## Render
1. In Render, choose New -> Web Service and connect the GitHub repository.
2. Choose Docker as the runtime/environment.
3. Leave the Dockerfile path as `./Dockerfile` and root directory blank (repository root).
4. Deploy. The app reads Render's `PORT` environment variable and listens on `0.0.0.0`.
5. Open the generated `https://<service-name>.onrender.com` URL.

## Important notes
- The original CSV is included in the image. The app's uploaded CSVs and generated output are written to `uploads/` and `output/` inside the service filesystem. On hosting plans without a persistent disk, these generated files may be lost when the instance is replaced or restarted.
- This is a student demonstration project. Do not upload private or sensitive CSV data to a public deployment.
- Free hosting may sleep when idle and the first visit can take longer while the service wakes up.
- After deployment, verify dataset loading, sorting, both search methods, CSV upload, downloads, and charts using the public URL.
