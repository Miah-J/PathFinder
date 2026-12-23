# Hosting and deploys

The API and the study database run on Render, at https://pathfinder-xwsf.onrender.com/. Render's free tier puts
the service to sleep when it is idle, so the first request after a quiet spell takes about 40 seconds while it wakes.

I first deployed the API on Azure App Service (B1, Linux, South Africa North) with the study database on Azure Database
for PostgreSQL, and moved both to Render when my Azure student credits ran out. The Azure copy of the API is still up as
a backup, at `https://pathfinder-api-ke.azurewebsites.net/`. A push to `main` that changes the server's files in `ml/`
still deploys it through `.github/workflows/deploy-api.yml`, which signs in to Azure with OpenID Connect and keeps no
password. The first automatic deploy succeeded on 5 November 2026, after I added a second federated credential for the
ID-based subject that GitHub now puts in its tokens. Resource names, manual deploys and costs are in
[ml/README.md](../ml/README.md), "Azure deploy". A deploy restarts the
site, and new matches fail on it for a minute or two.
