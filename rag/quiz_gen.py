#!/usr/bin/env python3
"""
Kaboot Quiz Generator — RAG pipeline for Spring Boot subprocess invocation.

Usage:
  python quiz_gen.py --mode prompt --prompt "5-question quiz about photosynthesis" --count 5  --key GROQ_API_KEY
  python quiz_gen.py --mode pdf    --url   "https://supabase.co/.../doc.pdf"       --count 10 --key GROQ_API_KEY
  python quiz_gen.py --mode pptx   --url   "https://supabase.co/.../slides.pptx"   --count 10 --key GROQ_API_KEY

Output: a single JSON object on stdout that matches CreateQuizRequest schema.
All diagnostic / progress messages go to stderr so stdout stays clean for the caller.

LLM: Groq API — https://groq.com  (free tier, no credit card, LPU-powered = fastest inference)
  Models: llama-3.3-70b-versatile (smart) / llama-3.1-8b-instant (ultra-fast)
  Get your free key at: https://console.groq.com/keys
"""

import argparse
import json
import os
import sys
import tempfile
import textwrap
import traceback
import urllib.request
import urllib.error


# ---------------------------------------------------------------------------
# 1. Text Extraction
# ---------------------------------------------------------------------------

def extract_text_pdf(path: str) -> str:
    try:
        import fitz
    except ModuleNotFoundError:
        print("[rag] missing 'pymupdf'. Run: pip install pymupdf", file=sys.stderr)
        sys.exit(1)
    doc = fitz.open(path)
    pages = [page.get_text() for page in doc]
    doc.close()
    return "\n\n".join(pages)


def extract_text_pptx(path: str) -> str:
    try:
        from pptx import Presentation
    except ModuleNotFoundError:
        print("[rag] missing 'python-pptx'. Run: pip install python-pptx", file=sys.stderr)
        sys.exit(1)
    prs = Presentation(path)
    chunks = []
    for slide_num, slide in enumerate(prs.slides, start=1):
        slide_text = []
        for shape in slide.shapes:
            if shape.has_text_frame:
                for para in shape.text_frame.paragraphs:
                    t = para.text.strip()
                    if t:
                        slide_text.append(t)
        if slide.has_notes_slide:
            notes = slide.notes_slide.notes_text_frame.text.strip()
            if notes:
                slide_text.append(f"[Notes] {notes}")
        if slide_text:
            chunks.append(f"--- Slide {slide_num} ---\n" + "\n".join(slide_text))
    return "\n\n".join(chunks)


# ---------------------------------------------------------------------------
# 2. Chunking
# ---------------------------------------------------------------------------

CHUNK_SIZE    = 1800
CHUNK_OVERLAP = 200

def chunk_text(text: str) -> list:
    if not text.strip():
        return []
    chunks = []
    start = 0
    while start < len(text):
        end = start + CHUNK_SIZE
        chunk = text[start:end]
        if end < len(text):
            last_period = chunk.rfind(". ")
            if last_period > CHUNK_SIZE // 2:
                chunk = chunk[: last_period + 1]
                end = start + last_period + 1
        chunks.append(chunk.strip())
        start = end - CHUNK_OVERLAP
    return [c for c in chunks if c]


# ---------------------------------------------------------------------------
# 3. Vector retrieval
# ---------------------------------------------------------------------------

def embed_and_retrieve(query: str, chunks: list, top_k: int = 8) -> list:
    try:
        from sentence_transformers import SentenceTransformer, util as st_util
        print("[rag] embedding chunks with sentence-transformers…", file=sys.stderr)
        model = SentenceTransformer("all-MiniLM-L6-v2")
        chunk_embeddings = model.encode(chunks, convert_to_tensor=True, show_progress_bar=False)
        query_embedding  = model.encode(query,  convert_to_tensor=True)
        scores = st_util.cos_sim(query_embedding, chunk_embeddings)[0]
        top_indices = scores.topk(min(top_k, len(chunks))).indices.tolist()
        return [chunks[i] for i in top_indices]
    except Exception as e:
        print(f"[rag] sentence-transformers fallback ({e}), using keyword scoring", file=sys.stderr)
        query_words = set(query.lower().split())
        ranked = sorted(chunks, key=lambda c: len(query_words & set(c.lower().split())), reverse=True)
        return ranked[:top_k]


# ---------------------------------------------------------------------------
# 4. LLM call via Groq API (OpenAI-compatible REST — no SDK needed)
#    Groq uses custom LPUs → fastest publicly available LLM inference
#    Free tier: no credit card, generous rate limits
#    Docs: https://console.groq.com/docs/openai
#    Keys: https://console.groq.com/keys
# ---------------------------------------------------------------------------

GROQ_API_URL   = "https://api.groq.com/openai/v1/chat/completions"
PRIMARY_MODEL  = "llama-3.3-70b-versatile"   # smart + free
FALLBACK_MODEL = "llama-3.1-8b-instant"      # ultra-fast fallback


def call_llm(prompt: str, api_key: str) -> str:
    """
    Call Groq (free tier) with the primary model; fall back on rate-limit.
    Raises RuntimeError on unrecoverable errors.
    """
    for model in [PRIMARY_MODEL, FALLBACK_MODEL]:
        print(f"[rag] calling {model} via Groq API…", file=sys.stderr)
        result = _groq_request(prompt, api_key, model)
        if result is not None:
            return result
        print(f"[rag] {model} rate-limited, trying fallback…", file=sys.stderr)

    raise RuntimeError(
        "All Groq models rate-limited. Wait a moment and retry, "
        "or check https://console.groq.com/"
    )


def _groq_request(prompt: str, api_key: str, model: str) -> str | None:
    """
    Returns response text, or None if rate-limited (429).
    Raises RuntimeError on other failures.
    """
    print(f"[rag] → {model}", file=sys.stderr)

    payload = json.dumps({
        "model": model,
        "messages": [{"role": "user", "content": prompt}],
        "temperature": 0.7,
        "max_tokens": 4096,
    }).encode("utf-8")

    req = urllib.request.Request(
        GROQ_API_URL,
        data=payload,
        headers={
            "Content-Type":  "application/json",
            "Authorization": f"Bearer {api_key}",
            # Without a User-Agent, Cloudflare (which fronts Groq's API) returns
            # a 403 "error code: 1010" bot-detection block.
            "User-Agent":    "Mozilla/5.0 (compatible; KabootQuizGen/1.0)",
        },
        method="POST",
    )

    try:
        with urllib.request.urlopen(req, timeout=90) as resp:
            body = json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        raw_body = e.read().decode("utf-8")
        status   = e.code
        print(f"[rag] Groq raw error body ({status}): {raw_body[:300]}", file=sys.stderr)
        try:
            body = json.loads(raw_body)
        except json.JSONDecodeError:
            body = {}
        # body may be a dict OR a plain string — handle both safely
        if isinstance(body, dict):
            err_obj = body.get("error", {})
            err_msg = err_obj.get("message", raw_body) if isinstance(err_obj, dict) else str(err_obj)
        else:
            err_msg = str(body)
        if status == 429:
            print(f"[rag] {model} rate-limited (429): {err_msg}", file=sys.stderr)
            return None   # signal caller to try fallback model
        raise RuntimeError(f"Groq API error {status}: {err_msg}")

    if "error" in body:
        raise RuntimeError(f"Groq API error in response body: {body['error']}")

    try:
        return body["choices"][0]["message"]["content"]
    except (KeyError, IndexError) as exc:
        raise RuntimeError(f"Unexpected Groq response structure: {body}") from exc


# ---------------------------------------------------------------------------
# 5. Prompt construction
# ---------------------------------------------------------------------------

ANSWER_COLORS = ["#E21B3C", "#1368CE", "#26890C", "#FFA602"]

SYSTEM_INSTRUCTION = textwrap.dedent("""
    You are a quiz-generation assistant for an educational quiz platform called Kaboot.
    You must respond with ONLY valid JSON — no markdown, no code fences, no explanation.

    The JSON must strictly follow this schema:
    {
      "title": string,
      "description": string,
      "isPublic": false,
      "questions": [
        {
          "text": string,
          "imageUrl": null,
          "timeLimit": 20,
          "points": 1000,
          "answers": [
            {"text": string, "correct": false, "color": "#E21B3C"},
            {"text": string, "correct": true,  "color": "#1368CE"},
            {"text": string, "correct": false, "color": "#26890C"},
            {"text": string, "correct": false, "color": "#FFA602"}
          ]
        }
      ]
    }

    Rules:
    - Exactly ONE answer per question must have correct: true.
    - Every question must have exactly 4 answers.
    - Colors must follow the fixed order: index 0=#E21B3C, 1=#1368CE, 2=#26890C, 3=#FFA602.
    - The correct answer may appear at any position among the 4 answers.
    - timeLimit is in seconds (default 20, use 30 for harder questions).
    - points default to 1000.
    - Output ONLY the JSON object. No extra text whatsoever.
""").strip()


def build_prompt_for_text(user_prompt: str, count: int) -> str:
    return f"{SYSTEM_INSTRUCTION}\n\nUser request: {user_prompt}\n\nGenerate exactly {count} questions."


def build_prompt_for_context(context: str, count: int, source_hint: str) -> str:
    return (
        f"{SYSTEM_INSTRUCTION}\n\n"
        f"Source material ({source_hint}):\n\"\"\"\n{context}\n\"\"\"\n\n"
        f"Generate exactly {count} quiz questions based ONLY on the source material above."
    )


# ---------------------------------------------------------------------------
# 6. Response parsing
# ---------------------------------------------------------------------------

def parse_quiz_json(raw: str) -> dict:
    text = raw.strip()
    # Strip accidental ```json ... ``` fences
    if text.startswith("```"):
        lines = text.splitlines()
        text = "\n".join(lines[1:-1] if lines[-1].strip() == "```" else lines[1:])
    data = json.loads(text)
    # Enforce color order regardless of what the model returned
    for q in data.get("questions", []):
        for i, ans in enumerate(q.get("answers", [])):
            ans["color"] = ANSWER_COLORS[i % len(ANSWER_COLORS)]
    return data


# ---------------------------------------------------------------------------
# 7. File download
# ---------------------------------------------------------------------------

def download_file(url: str, suffix: str) -> str:
    print(f"[rag] downloading {url[:80]}…", file=sys.stderr)
    tmp = tempfile.NamedTemporaryFile(delete=False, suffix=suffix)
    with urllib.request.urlopen(url, timeout=60) as resp:
        tmp.write(resp.read())
    tmp.close()
    return tmp.name


# ---------------------------------------------------------------------------
# 8. Main
# ---------------------------------------------------------------------------

def main():
    parser = argparse.ArgumentParser(description="Kaboot RAG Quiz Generator")
    parser.add_argument("--mode",   required=True, choices=["prompt", "pdf", "pptx"])
    parser.add_argument("--prompt", default="")
    parser.add_argument("--url",    default="")
    parser.add_argument("--count",  type=int, default=5)
    parser.add_argument("--key",    required=True, help="Groq API key — free at https://console.groq.com/keys")
    args = parser.parse_args()

    try:
        if args.mode == "prompt":
            if not args.prompt:
                raise ValueError("--prompt is required for mode=prompt")
            print("[rag] mode=prompt → calling LLM…", file=sys.stderr)
            full_prompt = build_prompt_for_text(args.prompt, args.count)
            raw = call_llm(full_prompt, args.key)

        else:
            if not args.url:
                raise ValueError("--url is required for mode=pdf/pptx")

            suffix   = ".pdf" if args.mode == "pdf" else ".pptx"
            tmp_path = download_file(args.url, suffix)

            try:
                print(f"[rag] extracting text from {args.mode.upper()}…", file=sys.stderr)
                full_text = extract_text_pdf(tmp_path) if args.mode == "pdf" else extract_text_pptx(tmp_path)
            finally:
                os.unlink(tmp_path)

            if not full_text.strip():
                raise RuntimeError("No text could be extracted from the file")

            print(f"[rag] extracted {len(full_text)} chars → chunking…", file=sys.stderr)
            chunks = chunk_text(full_text)
            print(f"[rag] {len(chunks)} chunks → retrieving top-k…", file=sys.stderr)

            query      = f"Generate {args.count} quiz questions from this educational material"
            top_chunks = embed_and_retrieve(query, chunks, top_k=min(8, len(chunks)))
            context    = "\n\n---\n\n".join(top_chunks)

            source_hint = "PDF document" if args.mode == "pdf" else "PowerPoint presentation"
            full_prompt = build_prompt_for_context(context, args.count, source_hint)

            print("[rag] calling LLM with RAG context…", file=sys.stderr)
            raw = call_llm(full_prompt, args.key)

        print("[rag] parsing response…", file=sys.stderr)
        quiz = parse_quiz_json(raw)

        # Clean JSON to stdout — Spring reads this
        print(json.dumps(quiz, ensure_ascii=False))
        sys.exit(0)

    except Exception as e:
        print(f"[rag] ERROR: {e}", file=sys.stderr)
        traceback.print_exc(file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()