#!/bin/bash
# Runs once, on the first start of an EMPTY data volume (official postgres image entrypoint).
# Commit it with the executable bit (git update-index --chmod=+x docker/postgres-init/01-roles.sh)
# so the entrypoint executes it instead of sourcing it into its own shell.
#
# Creates the two project roles (master plan C6.6):
#   ledgercore_owner  owns the database and schema objects, runs Flyway. NOSUPERUSER.
#   ledgercore_app    used by the running application. NOSUPERUSER, no CREATE on the schema.
set -euo pipefail
: "${LEDGERCORE_DB_OWNER_PASSWORD:?LEDGERCORE_DB_OWNER_PASSWORD must be set}"
: "${LEDGERCORE_DB_APP_PASSWORD:?LEDGERCORE_DB_APP_PASSWORD must be set}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
     -v db_name="$POSTGRES_DB" \
     -v owner_role="${LEDGERCORE_DB_OWNER_USER:-ledgercore_owner}" \
     -v app_role="${LEDGERCORE_DB_APP_USER:-ledgercore_app}" \
     -v owner_pw="$LEDGERCORE_DB_OWNER_PASSWORD" \
     -v app_pw="$LEDGERCORE_DB_APP_PASSWORD" <<'SQL'
CREATE ROLE :"owner_role" LOGIN NOSUPERUSER NOCREATEROLE NOCREATEDB PASSWORD :'owner_pw';
CREATE ROLE :"app_role"   LOGIN NOSUPERUSER NOCREATEROLE NOCREATEDB PASSWORD :'app_pw';
ALTER DATABASE :"db_name" OWNER TO :"owner_role";
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO :"owner_role";   -- explicit; doesn't rely on PG15+ defaults
GRANT USAGE ON SCHEMA public TO :"app_role";              -- no CREATE for the app
SQL
