#!/usr/bin/env bash
# Creates the databases, users and schemas. Postgres runs this only when it has no data yet,
# so a change here takes effect after `just infra-reset`.
set -euo pipefail

run_sql() {
  psql --set=ON_ERROR_STOP=1 --username="$POSTGRES_USER" --dbname=homestock --quiet "$@"
}

# Every user may connect to a new database by default.
run_sql <<'SQL'
create user keycloak password 'keycloak-local-only';
create database keycloak owner keycloak;
revoke connect on database keycloak from public;
revoke connect on database homestock from public;
SQL

# A user that owns one schema, finds its tables there by default, and has no other rights.
# One transaction, so the user exists only when its schema does. The health check relies on it.
add_service() {
  local user=$1 schema=$2
  run_sql --single-transaction --set=user="$user" --set=schema="$schema" --set=password="${user/_/-}-local-only" <<'SQL'
create user :"user" password :'password';
grant connect on database homestock to :"user";
create schema :"schema" authorization :"user";
alter role :"user" in database homestock set search_path to :"schema";
SQL
}

add_service core_app core
add_service ai_app ai
add_service bff_app bff
