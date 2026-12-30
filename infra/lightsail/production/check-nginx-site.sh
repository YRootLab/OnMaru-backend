#!/bin/sh
# Read-only. Do not print expanded compose, Nginx config, cookies or credentials.
set -eu
DIR=/opt/onmaru/repo/infra/lightsail
compose() {
    docker compose --project-directory "$DIR" --env-file "$DIR/.env" -f "$DIR/compose.yaml" "$@"
}
container=$(compose ps -q nginx)
[ -n "$container" ] || { echo 'Nginx is not running' >&2; exit 1; }
grep -Fq 'proxy_set_header Upgrade $onmaru_ws_upgrade;' "$DIR/nginx/site.conf" &&
grep -Fq 'proxy_set_header Connection $onmaru_ws_connection;' "$DIR/nginx/site.conf" &&
grep -Fq '/api/v1/map-rooms/' "$DIR/nginx/site.conf" || {
    echo 'Host site.conf is missing the planner WebSocket rules. Check the deployed revision.' >&2
    exit 1
}
echo 'Host WebSocket directives found.'
expected=$(sha256sum "$DIR/nginx/site.conf")
actual=$(docker exec "$container" sha256sum /etc/nginx/conf.d/default.conf)
if [ "${expected%% *}" != "${actual%% *}" ]; then
    echo 'Nginx site.conf differs from the mounted default.conf. Check NGINX_SITE_CONFIG and recreate only nginx after validating the candidate.' >&2
    exit 1
fi
docker exec "$container" nginx -t
# -T parses the files currently visible on disk. It cannot inspect an old worker's in-memory state.
docker exec "$container" nginx -T 2>/dev/null | grep -Fq 'proxy_set_header Upgrade $onmaru_ws_upgrade;' || {
    echo 'The WebSocket site is not in the parsed Nginx configuration.' >&2
    exit 1
}
echo 'Production Nginx mount matches site.conf and passes syntax validation.'
