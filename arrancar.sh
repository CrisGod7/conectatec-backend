#!/usr/bin/env bash
# Arranca la API local con las credenciales de TiDB (fuera del repo)
cd "$(dirname "$0")"
source ~/Projects/microservicios/tidb.env
source ~/Projects/conectatec.env
exec java -jar target/api-1.0.0.jar
