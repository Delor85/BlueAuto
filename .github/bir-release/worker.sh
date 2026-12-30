#!/usr/bin/env bash
set -euo pipefail
umask 077
mode=$(head -n1 .github/bir-release/activation-001)
[[ "$mode" = 'inspect' || "$mode" = 'activate' ]]
cd cloudflare
tmp=$(mktemp -d)
cfg=wrangler.production.jsonc
trap 'rm -f "$cfg" "$tmp"/{bookmark,status,migrations,gate,check,new,health}; rmdir "$tmp" 2>/dev/null || true' EXIT
export CI=true NO_COLOR=1
node scripts/prepare-production-config.mjs
node -e 'const c=JSON.parse(require("fs").readFileSync("wrangler.production.jsonc"));if(c.name!=="blue-magic-api"||c.main!=="src/production-v280.js"||!c.keep_vars||c.d1_databases.length!==1||c.d1_databases[0].database_name!=="blue-magic"||c.d1_databases[0].database_id!==process.env.CLOUDFLARE_D1_DATABASE_ID)throw Error("Deployment scope mismatch")'
wr() { ./node_modules/.bin/wrangler "$@" --config "$cfg"; }
health() {
  curl -fsS --max-time 18 --retry 2 "https://blue-magic-api.mbolodelorpro.workers.dev/api?action=health&release=001-$(date +%s)" > "$tmp/health" || return 1
  node -e 'let d=JSON.parse(require("fs").readFileSync(process.argv[1])).data;if(!d||d.service!=="blue-magic-api"||d.database!=="online"||d.version!==process.argv[2]||(d.version==="0.0.1-cloudflare"&&!d.capabilities.bir_commerce))process.exit(1);console.log("Health verified",d.version,d.database);' "$tmp/health" "$1"
}
version() {
  node -e 'let r=JSON.parse(require("fs").readFileSync(process.argv[1]));let v=r.versions??r.deployment?.versions;if(!v||v.length!==1||Number(v[0].percentage)!==100||!/^[0-9a-f-]{36}$/i.test(v[0].version_id))throw Error("Expected one active Worker version");process.stdout.write(v[0].version_id);' "$1"
}
guard() {
  wr d1 execute blue-magic --remote --json --command "$1" > "$tmp/gate"
  node -e 'let r=JSON.parse(require("fs").readFileSync(process.argv[1]));if(!r[0].success||Number(r[0].results[0].safe)!==1)throw Error("Safety check failed: "+process.argv[2]);console.log("Verified",process.argv[2]);' "$tmp/gate" "$2"
}
health 2.9.2-cloudflare
wr deploy --dry-run > /dev/null
wr deployments status --json > "$tmp/status"
previous=$(version "$tmp/status")
echo "Active deployment identified"
wr d1 time-travel info blue-magic --json > "$tmp/bookmark"
node -e 'let t=JSON.parse(require("fs").readFileSync(process.argv[1]));if(!t.bookmark&&!t.result?.bookmark)throw Error("Missing D1 recovery point");console.log("D1 recovery point verified",new Date().toISOString());' "$tmp/bookmark"
wr d1 migrations list blue-magic --remote > "$tmp/migrations"
pending=$(grep -Eo '[0-9]{4}_[a-z0-9_]+\.sql' "$tmp/migrations" | sort -u || true)
expected=$(printf '%s\n' 0010_coherence_recovery_and_reconciliation.sql 0011_canonical_identity_participant_results.sql 0012_bir_commerce.sql)
test "$pending" = "$expected" || { echo 'Unexpected migration set'; exit 1; }
echo "Only D1 migrations 0010, 0011 and 0012 outstanding"
guard "SELECT NOT EXISTS(SELECT 1 FROM devices WHERE mode='HYBRID' AND active=1 AND robot_enabled=1) AS safe" 'no enabled hybrid Robot at risk'
guard "SELECT NOT EXISTS(SELECT 1 FROM commands WHERE state IN ('LEASED','DIALING','AWAITING_PIN','PIN_SUBMITTED','AWAITING_RESULT') AND operation IN ('RETAIL_TRANSFER','DISTRIBUTION_TRANSFER')) AS safe" 'no financial command being processed'
if [[ "$mode" = 'inspect' ]]; then
 echo 'Read-only checks complete'
 exit 0
fi
wr d1 migrations apply blue-magic --remote > "$tmp/check"
wr d1 migrations list blue-magic --remote > "$tmp/migrations"
grep -q 'No migrations to apply' "$tmp/migrations"
guard "SELECT (SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('bir_posts','bir_rooms','bir_allocations','node_identity_aliases','reconciliation_rows'))=5 AND NOT EXISTS (SELECT 1 FROM pragma_foreign_key_check) AS safe" 'schema integrity and all commerce tables'
wr deployments status --json > "$tmp/new"
test "$(version "$tmp/new")" = "$previous"
if wr deploy --message 'BIR 0.0.1 signed vc71' > "$tmp/check"; then
  for n in 1 2 3 4 5 6; do
    if health 0.0.1-cloudflare; then
      echo 'BIR 0.0.1 deployment verified'
      exit 0
    fi
    sleep 6
  done
fi
wr deployments status --json > "$tmp/new"
current=$(version "$tmp/new")
if [[ "$current" != "$previous" ]] && grep -Fiq "$current" "$tmp/check"; then
  wr rollback "$previous" --yes --message 'Revert BIR after failed health check' >/dev/null
  health 2.9.2-cloudflare
fi
echo 'Deployment check failed. Retain the new D1 tables and all customer records.'
exit 1
