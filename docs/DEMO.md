# Antes de una demostración

El servicio gratis de Render se duerme a los 15 minutos sin tráfico y tarda cerca de 1 minuto en despertar. Para que no pase, `mantener-despierto.sh` hace un login real en la API (despierta Render y calienta las conexiones a TiDB).

## Mantenerlo despierto desde esta PC

Un temporizador de systemd (usuario) lo ejecuta cada 10 minutos y **se apaga solo** al pasar `LIMITE` (por defecto 2026-12-09 12:00).

```bash
systemctl --user list-timers conectatec-despierto.timer   # ver cuándo corre
cat ~/.local/state/conectatec-despierto.log               # historial (200 = bien)
systemctl --user stop conectatec-despierto.timer          # detenerlo
systemctl --user enable --now conectatec-despierto.timer  # volver a encenderlo
```

Archivos: `~/.config/systemd/user/conectatec-despierto.{service,timer}`. La contraseña de las cuentas de prueba la lee de `~/Projects/conectatec.env` al ejecutarse; no está en el repositorio.

Requisitos: la PC encendida y con internet (la tapa no suspende si está conectada a la corriente).

## Despertarlo a mano

```bash
./mantener-despierto.sh                                           # una llamada
curl -s -o /dev/null -w '%{http_code} %{time_total}s\n' https://conectatec-api.onrender.com/api/admin/resumen   # 401 = despierto
```

## Lista rápida para la demo
1. Ver que el log del temporizador tenga `200` recientes.
2. En el teléfono, abrir la app e iniciar sesión (con la contraseña de `SEMILLA_PASSWORD`) un par de minutos antes.
3. Tener a mano las tres cuentas: `admin@`, `docente@` y `alumno@conectatec.mx`.
4. Si algo falla, el APK está en `~/Downloads/ConectaTec.apk`.
