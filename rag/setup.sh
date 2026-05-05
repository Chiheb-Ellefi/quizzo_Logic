#!/usr/bin/env bash
# ────────────────────────────────────────────────
# Kaboot RAG setup script
# Run once from the project root:  bash rag/setup.sh
# ────────────────────────────────────────────────
set -e

VENV_DIR="rag/.venv"

echo "→ Creating Python virtual environment at $VENV_DIR"
python3 -m venv "$VENV_DIR"

echo "→ Activating venv and installing dependencies"
source "$VENV_DIR/bin/activate"

pip install --upgrade pip --quiet

# Try full install (with sentence-transformers for vector retrieval)
if pip install -r rag/requirements.txt --quiet; then
    echo "✓ Full install complete (vector retrieval enabled)"
else
    echo "⚠ Full install failed — falling back to minimal install (keyword retrieval)"
    pip install -r rag/requirements-minimal.txt --quiet
    echo "✓ Minimal install complete"
fi

deactivate

echo ""
echo "✓ Setup done. Add these to your application.properties (or env vars):"
echo ""
echo "  kaboot.gemini.api-key=YOUR_GEMINI_API_KEY"
echo "  kaboot.rag.script-path=$(pwd)/rag/quiz_gen.py"
echo "  kaboot.rag.python-executable=$(pwd)/rag/.venv/bin/python3"
echo ""
