# Kaboot Backend (formerly QuizBlitz)

Spring Boot 3.2 REST API + Python RAG quiz generation pipeline.

---

## Stack

- **Java 17+** / Spring Boot 3.2
- **Spring Security** + JWT (JJWT 0.12)
- **Spring Data JPA** + Hibernate
- **H2** (dev, in-memory) → swap to **PostgreSQL** via env vars
- **Python 3.10+** RAG pipeline (PyMuPDF, python-pptx, sentence-transformers, Gemini)

---

## Quick Start

### 1. Set up the Python RAG environment

```bash
bash rag/setup.sh
```

This creates a virtualenv at `rag/.venv` and installs all Python dependencies.

### 2. Configure credentials

Copy the output of the setup script into `src/main/resources/application.properties`
or set these as environment variables:

```env
GEMINI_API_KEY=your-gemini-api-key
RAG_SCRIPT_PATH=/absolute/path/to/rag/quiz_gen.py
PYTHON_EXEC=/absolute/path/to/rag/.venv/bin/python3
DB_URL=jdbc:postgresql://localhost:5432/kaboot     # optional, H2 used by default
JWT_SECRET=your-super-secret-jwt-key-256-bits-min
```

### 3. Run the server

```bash
./mvnw spring-boot:run
```

Starts on **http://localhost:8080**

---

## API Endpoints

### Auth — `/api/auth`
| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/auth/register` | ❌ | Register |
| POST | `/api/auth/login` | ❌ | Login, get JWT |
| GET  | `/api/auth/me` | ✅ | Current user |

### Quizzes — `/api/quizzes`
| Method | Path | Auth | Description |
|--------|------|------|-------------|
| GET | `/api/quizzes` | ✅ | List public quizzes |
| GET | `/api/quizzes/mine` | ✅ | My quizzes |
| POST | `/api/quizzes` | ✅ | Create quiz |
| GET | `/api/quizzes/{id}` | ✅ | Quiz detail |
| PUT | `/api/quizzes/{id}` | ✅ | Update quiz |
| DELETE | `/api/quizzes/{id}` | ✅ | Delete quiz |
| **POST** | **`/api/quizzes/generate/ai`** | ✅ | **Generate quiz from text prompt** |
| **POST** | **`/api/quizzes/generate/pdf`** | ✅ | **Generate quiz from PDF URL** |
| **POST** | **`/api/quizzes/generate/presentation`** | ✅ | **Generate quiz from PPTX URL** |

### Game Sessions — `/api/games`
| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/games/create` | ✅ | Host: create session |
| POST | `/api/games/join` | ✅ | Join via PIN (authenticated) |
| **POST** | **`/api/games/join-anonymous`** | ❌ | **Join via PIN (no account needed)** |
| GET | `/api/games/{sessionId}` | ✅ | Poll session state |
| POST | `/api/games/{sessionId}/start` | ✅ | Start game |
| GET | `/api/games/{sessionId}/current-question` | ✅ | Active question |
| POST | `/api/games/{sessionId}/answer` | ✅ | Submit answer |
| POST | `/api/games/{sessionId}/next` | ✅ | Next question |
| GET | `/api/games/{sessionId}/leaderboard` | ✅ | Mid-game leaderboard |
| GET | `/api/games/{sessionId}/results` | ✅ | Final results |

### Users — `/api/users`
| Method | Path | Auth | Description |
|--------|------|------|-------------|
| GET | `/api/users/profile` | ✅ | Get profile |
| PUT | `/api/users/profile` | ✅ | Update profile |

---

## Generation Payloads

### AI Prompt
```json
POST /api/quizzes/generate/ai
{
  "prompt": "5-question quiz about the water cycle for 4th graders",
  "questionCount": 5
}
```

### PDF
```json
POST /api/quizzes/generate/pdf
{
  "fileUrl": "https://your-supabase.co/storage/v1/object/public/docs/chapter1.pdf",
  "questionCount": 10
}
```

### PPTX
```json
POST /api/quizzes/generate/presentation
{
  "fileUrl": "https://your-supabase.co/storage/v1/object/public/docs/lecture.pptx",
  "questionCount": 10
}
```

### Anonymous Join
```json
POST /api/games/join-anonymous
{
  "pin": "123456",
  "nickname": "CoolPlayer99",
  "avatarUrl": "https://api.dicebear.com/7.x/avataaars/svg?seed=Felix"
}
```

---

## How the RAG Pipeline Works

```
Flutter client uploads file → Supabase Storage
Flutter sends URL → POST /api/quizzes/generate/pdf
Spring receives request → QuizGenerationService.generateFromPdf()
Spring fires ProcessBuilder → python3 rag/quiz_gen.py --mode pdf --url ... --count 10 --key ...
Python script:
  1. Downloads file from Supabase URL
  2. Extracts text  (PyMuPDF for PDF / python-pptx for PPTX)
  3. Chunks text into 1800-char overlapping segments
  4. Embeds chunks with sentence-transformers (all-MiniLM-L6-v2)
  5. Retrieves top-8 chunks most relevant to the quiz-generation query
  6. Builds a structured prompt with the retrieved context
  7. Calls Gemini 1.5 Flash via REST API
  8. Parses + validates the JSON response
  9. Prints final JSON to stdout and exits 0
Spring reads stdout → deserializes into CreateQuizRequest → saves quiz → returns QuizResponse
```

No HTTP server runs for the Python process. Spring communicates only through stdin/stdout.

---

## Project Structure

```
kaboot/
├── pom.xml
├── rag/
│   ├── quiz_gen.py          ← RAG + Gemini script
│   ├── requirements.txt     ← Full deps (with sentence-transformers)
│   ├── requirements-minimal.txt  ← Minimal deps (keyword fallback)
│   └── setup.sh             ← One-shot venv + install script
└── src/main/java/com/quizblitz/
    ├── config/
    │   ├── JacksonConfig.java
    │   ├── SecurityConfig.java
    │   └── GlobalExceptionHandler.java
    ├── controller/
    │   ├── AuthController.java
    │   ├── QuizController.java      ← + 3 generate endpoints
    │   ├── GameController.java      ← + join-anonymous endpoint
    │   └── UserController.java
    ├── dto/
    │   ├── request/  (AiGenerateRequest, FileGenerateRequest, AnonymousJoinRequest, …)
    │   └── response/ (AnonymousJoinResponse, PlayerResponse w/ avatarUrl, …)
    ├── entity/
    │   └── Player.java              ← + avatarUrl, anonymous flag
    ├── service/
    │   ├── QuizGenerationService.java  ← fires Python subprocess
    │   ├── AnonymousGameService.java   ← anonymous join logic
    │   ├── AuthService.java
    │   ├── QuizService.java
    │   ├── GameService.java
    │   └── UserService.java
    └── security/
        ├── JwtUtil.java
        └── JwtAuthFilter.java
```
