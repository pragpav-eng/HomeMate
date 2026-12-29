#!/usr/bin/env bash
# HomeMate's own MongoDB on port 27018, as a one-node replica set (needed for
# transactions). It does not touch any MongoDB already running on 27017.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .data/db

if ! mongosh --port 27018 --quiet --eval 'db.runCommand({ping:1})' >/dev/null 2>&1; then
  mongod --dbpath .data/db --port 27018 --bind_ip 127.0.0.1 --replSet rs0 \
    --fork --logpath .data/mongod.log >/dev/null
fi

mongosh --port 27018 --quiet --eval \
  'try { rs.status() } catch (e) { rs.initiate({_id:"rs0",members:[{_id:0,host:"127.0.0.1:27018"}]}) }' >/dev/null
echo "HomeMate database is running on port 27018"
