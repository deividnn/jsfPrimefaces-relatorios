#!/usr/bin/env bash
# Script idempotente de setup e verificacao de ambiente para Linux (OpenJDK 25 e Kiri)
set -euo pipefail

# Processa argumentos de linha de comando (--skip-install apenas valida o ambiente)
SKIP_INSTALL=false
for arg in "$@"; do
  case "$arg" in
    --skip-install)
      SKIP_INSTALL=true
      ;;
    *)
      echo "Uso: $0 [--skip-install]"
      exit 1
      ;;
  esac
done

# Detecta a arquitetura da CPU para selecionar o pacote correto do Kiri
ARCH="$(uname -m)"
case "$ARCH" in
  x86_64|amd64)
    KIRI_ARCH="x86_64"
    ;;
  aarch64|arm64)
    KIRI_ARCH="arm64"
    ;;
  *)
    echo "Arquitetura nao suportada: $ARCH" >&2
    exit 1
    ;;
esac

# Identifica o gerenciador de pacotes disponivel na distribuicao Linux
detect_pkg_manager() {
  if command -v apt-get >/dev/null 2>&1; then
    echo "apt-get"
  elif command -v dnf >/dev/null 2>&1; then
    echo "dnf"
  elif command -v yum >/dev/null 2>&1; then
    echo "yum"
  elif command -v zypper >/dev/null 2>&1; then
    echo "zypper"
  else
    echo "unknown"
  fi
}

PKG_MGR="$(detect_pkg_manager)"

# 1. Verificacao e instalacao opcional do OpenJDK 25
echo "=== Verificando OpenJDK 25 ==="
JAVA_OK=false
if command -v java >/dev/null 2>&1; then
  if java -version 2>&1 | grep -Eq 'version "25(\.|")'; then
    JAVA_OK=true
  fi
fi

if [ "$JAVA_OK" = false ] && [ "$SKIP_INSTALL" = false ]; then
  echo "Instalando OpenJDK 25 usando $PKG_MGR..."
  case "$PKG_MGR" in
    apt-get)
      sudo apt-get update -y
      sudo apt-get install -y openjdk-25-jdk || sudo apt-get install -y temurin-25-jdk
      ;;
    dnf)
      sudo dnf install -y java-25-openjdk-devel
      ;;
    yum)
      sudo yum install -y java-25-openjdk-devel
      ;;
    zypper)
      sudo zypper install -y java-25-openjdk-devel
      ;;
    *)
      echo "Gerenciador de pacotes nao suportado. Instale OpenJDK 25 manualmente." >&2
      ;;
  esac
fi

if command -v java >/dev/null 2>&1; then
  java -version 2>&1 | head -n 2
else
  echo "AVISO: Java 25 nao encontrado no PATH."
fi

# 2. Verificacao e instalacao opcional do Kiri (runkiri.com) via pacote .deb ou .rpm
echo ""
echo "=== Verificando Kiri (runkiri.com) ==="
KIRI_OK=false
if command -v docker >/dev/null 2>&1 && docker context ls 2>/dev/null | grep -q "kiri"; then
  KIRI_OK=true
fi

if [ "$KIRI_OK" = false ] && [ "$SKIP_INSTALL" = false ]; then
  MANIFEST="$(curl -fsSL https://runkiri.com/downloads.js)"
  case "$PKG_MGR" in
    apt-get)
      PKG_KEY="linux-deb-${KIRI_ARCH}"
      PKG_EXT="deb"
      ;;
    dnf|yum|zypper)
      PKG_KEY="linux-rpm-${KIRI_ARCH}"
      PKG_EXT="rpm"
      ;;
    *)
      PKG_KEY=""
      PKG_EXT=""
      ;;
  esac

  if [ -n "$PKG_KEY" ]; then
    PKG_URL="$(echo "$MANIFEST" | grep -Eo "https://[^\"'[:space:]]+\.${PKG_EXT}" | grep -E "$KIRI_ARCH|amd64|arm64" | head -n 1 || true)"
    if [ -n "$PKG_URL" ]; then
      TMP_PKG="/tmp/kiri.${PKG_EXT}"
      echo "Baixando $PKG_URL ..."
      curl -fsSL "$PKG_URL" -o "$TMP_PKG"
      if [ "$PKG_EXT" = "deb" ]; then
        sudo apt-get install -y "$TMP_PKG"
      elif [ "$PKG_MGR" = "dnf" ]; then
        sudo dnf install -y "$TMP_PKG"
      elif [ "$PKG_MGR" = "yum" ]; then
        sudo yum localinstall -y "$TMP_PKG"
      elif [ "$PKG_MGR" = "zypper" ]; then
        sudo zypper install -y "$TMP_PKG"
      fi
      rm -f "$TMP_PKG"
    else
      echo "AVISO: Nao foi possivel localizar o pacote $PKG_KEY em downloads.js."
    fi
  fi
fi

if command -v docker >/dev/null 2>&1; then
  docker --version
else
  echo "AVISO: Docker/Kiri CLI nao encontrado no PATH."
fi

echo ""
echo "=== Verificacao concluida ==="
