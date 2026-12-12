#!/usr/bin/env bash
set -euo pipefail
# Ejecutar en el EC2 existente después de revisar la configuración privada.
cd /home/ec2-user/s8-release
sudo docker build -t duoc-reservas-s8:local .
sudo test -f /home/ec2-user/s8-private/app.env
sudo docker inspect duoc-rabbit-s8 >/dev/null
BACKUP="duoc-reservas-pre-s8-$(date +%Y%m%d%H%M%S)"
sudo docker stop duoc-reservas
sudo docker rename duoc-reservas "$BACKUP"
restore_on_error() {
  result=$?
  if [ "$result" -ne 0 ]; then
    sudo docker rm -f duoc-reservas >/dev/null 2>&1 || true
    sudo docker rename "$BACKUP" duoc-reservas
    sudo docker start duoc-reservas >/dev/null
  fi
}
trap restore_on_error EXIT
sudo docker run -d --name duoc-reservas --restart unless-stopped --memory 768m   --network duoc-s8 -p 8080:8080 --env-file /home/ec2-user/s8-private/app.env   -e RABBITMQ_HOST=duoc-rabbit-s8 -e RABBITMQ_USER=tickets   -e TICKETS_DIR=/tickets -e AWS_REGION=us-east-1   -e S3_BUCKET=duoc-cdy2204-tickets-763911473229-20261104   -v /mnt/efs/tickets:/tickets -v /home/ec2-user/duoc-data:/app/data   duoc-reservas-s8:local >/dev/null
for i in $(seq 1 30); do
  status=$(curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/api/eventos || true)
  if [ "$status" = 401 ]; then
    echo 'ARRANQUE_CONFIRMADO_401_NO_ACREDITA_FUNCIONALIDAD_AUTENTICADA'
    exit 0
  fi
  sleep 2
done
exit 1
