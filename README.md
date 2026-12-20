# Personal Learning Platform

This is a personal learning environment that turns course materials into an interconnected learning system. 
The user can upload lecture slides, textbook chapters, homework assignments, personal notes, practice exams, study guides, etc.
The application processes these materials and helps you learn the underlying concepts. 

# Tech Stack

Backend: Java + Spring Boot
Frontend: React + Vite + TypeScript + TanStackQuery + TailwindCSS  
Database: PostgreSQL

# Getting Started

You need Java 27, Node 22.12 or newer, and PostgreSQL running on port 5432. Run these commands in PowerShell from the project folder.

**First time only:**

```powershell
# Creates the databases. Asks for your PostgreSQL admin password.
powershell -ExecutionPolicy Bypass -File scripts/setup-database.ps1

cd frontend
npm install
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

The page shows whether the backend and database are connected.

# Tests

```powershell
cd backend
.\mvnw.cmd test    # needs PostgreSQL running
```

```powershell
cd frontend
npm test
```

# Database Changes

Add SQL files such as `V1__create_documents.sql` to `backend/src/main/resources/db/migration`. They run automatically when the backend starts. Don't edit a file once it has run; add a new one instead.

# System Ideas

- Document processing: Asynchronous ingestion pipeline with job queues.
- Storage: PostgreSQL for structured information, object storage for documents.
- Search: Full-text search combined with vector similarity search.
- Knowledge representation: Graph-based relationships between concepts.
- Scheduling: Implement your own spaced-repetition algorithm.
- AI: Retrieval-augmented generation with source attribution.
- Evaluation: Measure generated question quality, retrieval accuracy, and answer correctness.
- Automatically detecting prerequisite relationships.