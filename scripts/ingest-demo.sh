#!/usr/bin/env sh
set -eu

curl --request POST "http://localhost:8080/tenants/ledger-tv/assets/ingestions" \
  --header "Content-Type: application/json" \
  --data '{"creatorId":"creator-7","assetId":"asset-42","contentType":"video/mp4","maxBytes":52428800}'
