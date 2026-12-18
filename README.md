# Knowledge Hub AI (MARV1N Onboarding Assistant)

An intelligent, multi-modal Retrieval-Augmented Generation (RAG) assistant designed for enterprise knowledge management and onboarding. Features semantic search using pgvector, recursive chunking, visual RAG attachment extraction, and automated SharePoint synchronization.

---

## Prerequisites

Before running the application, make sure you have the following installed:

- **Java 21 LTS** (`java -version` should report version 21)
- **Docker & Docker Compose** (for PostgreSQL with `pgvector`)
- **Git**

---

## 1. Important Configuration (API Keys & Secrets)

For security, API keys and credentials are **masked with placeholders** in `src/main/resources/application.properties`. 

Before testing chat or document ingestion, open `src/main/resources/application.properties` and provide your credentials:

```properties
# -------------------------------------------------------------------
# Google Gemini API Configuration
# -------------------------------------------------------------------
gemini.api.key=YOUR_GEMINI_API_KEY_HERE
gemini.base.url=https://generativelanguage.googleapis.com/v1beta
gemini.model=gemini-3.5-flash
llm.provider=gemini

# -------------------------------------------------------------------
# SharePoint Online Integration (Microsoft Graph API)
# -------------------------------------------------------------------
# Set to 'false' if you do not want to sync from SharePoint
sharepoint.enabled=true
sharepoint.tenant-id=YOUR_AZURE_TENANT_ID
sharepoint.client-id=YOUR_AZURE_CLIENT_ID
sharepoint.client-secret=YOUR_AZURE_CLIENT_SECRET
sharepoint.site-url=https://your-tenant.sharepoint.com/sites/YourSite
```

> **Tip:** If you only want to test local document upload via Postman and do not have SharePoint access, set `sharepoint.enabled=false`.

---

## 2. How to Run the Application

### Step 1: Start the PostgreSQL Database (with pgvector)
Run the provided Docker Compose file to start the PostgreSQL instance:

```bash
docker compose up -d
```

This starts `marvin-postgres` on port `5432` with database `marvin_onboarding` and user `marvin_user`.

### Step 2: Set Timezone & Run Spring Boot

> **Note for Windows / IST users:** PostgreSQL 16 standardizes the Indian timezone name as `Asia/Kolkata`. Ensure the JVM passes this timezone name to avoid JDBC connection errors.

**On Windows (PowerShell):**
```powershell
$env:JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Kolkata"
.\gradlew bootRun
```

**On Linux / macOS:**
```bash
export JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Kolkata"
./gradlew bootRun
```

The application will start on port **8081**:
- **Chat Interface:** [http://localhost:8081](http://localhost:8081)
- **Admin Panel:** [http://localhost:8081/admin.html](http://localhost:8081/admin.html)
- **Login / Signup:** [http://localhost:8081/login.html](http://localhost:8081/login.html)

---

## 3. User Credentials & Authentication

| Role | Username | Password | Notes |
| :--- | :--- | :--- | :--- |
| **ADMIN** | `admin` | `admin123` | Seeded automatically on startup. Required for admin panel & document ingestion APIs. |
| **USER** | *Any username* | *None required* | Entering any username in the chat UI automatically creates a chat session user. |
| **Custom** | *Self-registered* | Min. 6 chars | Register new accounts via `/login.html` or `POST /auth/signup`. |

---

## 4. How to Manually Upload / Ingest Documents via Postman

You can manually upload documents to the RAG knowledge base using the `/api/documents/ingest` endpoint.

### Supported File Types:
- `.pdf`, `.docx`, `.txt`, `.md`
- Maximum file size: **20 MB**

### Postman Setup Steps:

1. **Method & URL:**
   - Method: `POST`
   - URL: `http://localhost:8081/api/documents/ingest`

2. **Authorization:**
   - Go to the **Authorization** tab.
   - Select Type: **Basic Auth**.
   - Username: `admin`
   - Password: `admin123`

3. **Headers:**
   - Leave `Content-Type` blank or let Postman automatically manage `multipart/form-data`.

4. **Body:**
   - Go to the **Body** tab.
   - Select **form-data**.
   - In the **KEY** column, enter: `file`
   - Hover over the right side of the `file` field, click the dropdown, and change it from **Text** to **File**.
   - In the **VALUE** column, click **Select Files** and choose your document (e.g., `sample.pdf` or `sample.docx`).

5. **Send Request:**
   - Click **Send**.

### Expected Response:
```json
{
  "documentId": "4c944d18-7253-41bb-98a0-7b2434fa5257",
  "filename": "sample.docx",
  "status": "COMPLETED",
  "chunkCount": 14,
  "sourceType": "MANUAL_UPLOAD",
  "ingestedAt": "2026-12-18T18:00:00"
}
```

### Other Document Management Endpoints:
All endpoints below require **Basic Auth** (`admin` / `admin123`):
- **List all documents:** `GET http://localhost:8081/api/documents`
- **Get document metadata:** `GET http://localhost:8081/api/documents/{documentId}`

---

## 5. How to Test the Chatbot

### Option A: Web UI
1. Open [http://localhost:8081](http://localhost:8081) in your browser.
2. Enter your name or username.
3. Ask questions based on the ingested documents.

### Option B: Postman / cURL
- **Method:** `POST`
- **URL:** `http://localhost:8081/chat/v2`
- **Headers:** `Content-Type: application/json`
- **Body (raw JSON):**
  ```json
  {
    "username": "testuser",
    "message": "What are the key onboarding guidelines?"
  }
  ```
- **Response Format:**
  ```json
  {
    "answer": "Based on the onboarding documentation...",
    "sources": ["sample.docx (Section 2)"],
    "attachments": [
      {
        "imageId": "uuid...",
        "imageUrl": "/api/images/uuid...",
        "caption": "Workflow diagram"
      }
    ]
  }
  ```

---

## 6. Stopping the Services

- **Stop Spring Boot:** Press `Ctrl + C` in the terminal where `./gradlew bootRun` is running.
- **Stop Database:**
  ```bash
  docker compose down
  ```
