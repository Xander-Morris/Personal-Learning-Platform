# Personal Learning Platform

This is a personal learning environment that turns course materials into an interconnected learning system. 
The user can upload lecture slides, textbook chapters, homework assignments, personal notes, practice exams, study guides, etc.
However, I actually would like to have a Canvas integration as well that can easily grab data from Canvas
and see all the information for the classes there
without the user having to manually upload information from the classes themselves. 
The application processes these materials and helps you learn the underlying concepts. 

# Documentation

How the system works, and why it is built this way: [docs/README.md](docs/README.md).

# Tech Stack

Backend: Java + Spring Boot
Frontend: React + Vite + TypeScript + TanStackQuery + TailwindCSS  
Database: PostgreSQL

# Getting Started

You need Java 27, Node 22.12 or newer, and PostgreSQL running on port 5432. For topics and explanations, also install [Ollama](https://ollama.com/download). It is free and runs on your computer. Run these commands in PowerShell from the project folder.

**First time only:**

```powershell
# Creates the databases. Asks for your PostgreSQL admin password.
powershell -ExecutionPolicy Bypass -File scripts/setup-database.ps1

cd extension
npm install
cd ../frontend
npm install
```

```powershell
# Optional. Downloads the model that finds topics, about 7 GB.
ollama pull gemma4:12b-it-qat
```

**Start the backend** (http://localhost:8080):

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

**Start the frontend** in a second terminal, then open http://localhost:5173:

```powershell
cd frontend
npm run dev
```

Create an account on the page to sign in. The home page then guides you through installing the browser extension, which reads your classes from Canvas. After that, it shows what to do next, what to learn and what to review.

The backend uses the local database by default. To use another one, set `DATABASE_URL` in `backend/.env`, in either the `postgres://user:password@host/db` or `jdbc:postgresql://` form. Tests always use the local `learning_platform_test` database.

# Tests

```powershell
cd backend
.\mvnw.cmd test    # needs PostgreSQL running
```

```powershell
cd frontend
npm test
```

```powershell
cd extension
npm test
```

# Database Changes

Add SQL files such as `V5__create_documents.sql` to `backend/src/main/resources/db/migration`. They run automatically when the backend starts. Don't edit a file once it has run; add a new one instead.

# System Ideas

- Document processing: Asynchronous ingestion pipeline with job queues.
- Storage: PostgreSQL for structured information, object storage for documents.
- Search: Full-text search combined with vector similarity search.
- Knowledge representation: Graph-based relationships between concepts.
- Scheduling: Implement your own spaced-repetition algorithm.
- AI: Retrieval-augmented generation with source attribution.
- Evaluation: Measure generated question quality, retrieval accuracy, and answer correctness.
- Automatically detecting prerequisite relationships.