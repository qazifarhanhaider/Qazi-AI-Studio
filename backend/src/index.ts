import express, { Request, Response, NextFunction } from "express";
import admin from "firebase-admin";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import crypto from "crypto";

admin.initializeApp();

const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "(default)";
const db = getFirestore(admin.app(), DATABASE_ID);

const app = express();
app.use(express.json({ limit: "25mb" }));

interface AuthenticatedRequest extends Request {
  uid?: string;
}

// Verify Firebase Auth ID Token (and App Check header when enforced)
async function requireFirebaseAuth(req: AuthenticatedRequest, res: Response, next: NextFunction) {
  try {
    const authHeader = req.headers.authorization || "";
    const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
    if (!token) {
      res.status(401).json({ error: "Missing Firebase ID token" });
      return;
    }
    const decoded = await admin.auth().verifyIdToken(token);
    req.uid = decoded.uid;

    const appCheckToken = req.header("X-Firebase-AppCheck");
    if (appCheckToken) {
      await admin.appCheck().verifyToken(appCheckToken);
    }
    next();
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Unauthorized";
    res.status(401).json({ error: message });
  }
}

app.get("/health", (_req, res) => {
  res.json({ status: "ok", service: "qazi-ai-studio-backend" });
});

// 1. POST /api/story/analyze
app.post("/api/story/analyze", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const { storyText, language = "en" } = req.body;
    if (!storyText || typeof storyText !== "string") {
      res.status(400).json({ error: "storyText is required" });
      return;
    }
    const apiKey = process.env.GEMINI_SERVER_API_KEY;
    if (!apiKey) {
      res.status(501).json({ error: "GEMINI_SERVER_API_KEY not set on server; Android client uses Firebase AI Logic directly." });
      return;
    }
    const upstream = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${apiKey}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ parts: [{ text: `Analyze this ${language} story into structured scene JSON:\n${storyText}` }] }]
        })
      }
    );
    const data = await upstream.json();
    res.status(upstream.status).json(data);
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Story analysis error" });
  }
});

// 2. POST /api/characters/generate
app.post("/api/characters/generate", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const { prompt, model = "black-forest-labs/FLUX.1-schnell" } = req.body;
    const hfToken = process.env.HF_API_TOKEN;
    if (!hfToken) {
      res.status(501).json({ error: "HF_API_TOKEN not configured on backend server." });
      return;
    }
    const upstream = await fetch(`https://api-inference.huggingface.co/models/${model}`, {
      method: "POST",
      headers: { Authorization: `Bearer ${hfToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ inputs: prompt })
    });
    if (!upstream.ok) {
      res.status(upstream.status).json({ error: await upstream.text() });
      return;
    }
    const buffer = Buffer.from(await upstream.arrayBuffer());
    res.json({ imageBase64: buffer.toString("base64") });
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Character generation error" });
  }
});

// 3. POST /api/images/generate
app.post("/api/images/generate", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const { prompt, model = "black-forest-labs/FLUX.1-schnell" } = req.body;
    const hfToken = process.env.HF_API_TOKEN;
    if (!hfToken) {
      res.status(501).json({ error: "HF_API_TOKEN not configured on backend server." });
      return;
    }
    const upstream = await fetch(`https://api-inference.huggingface.co/models/${model}`, {
      method: "POST",
      headers: { Authorization: `Bearer ${hfToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ inputs: prompt })
    });
    if (!upstream.ok) {
      res.status(upstream.status).json({ error: await upstream.text() });
      return;
    }
    const buffer = Buffer.from(await upstream.arrayBuffer());
    res.json({ imageBase64: buffer.toString("base64") });
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Image generation error" });
  }
});

// 4. POST /api/videos/generate (Async background job creation)
app.post("/api/videos/generate", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const uid = req.uid!;
    const { projectId = "default", sceneId = "", prompt, model, duration_sec = 5, image_base64 } = req.body;
    const videoUrl = process.env.VIDEO_PROVIDER_URL;
    if (!videoUrl) {
      res.status(501).json({ error: "VIDEO_PROVIDER_URL not configured on backend server." });
      return;
    }
    const jobId = crypto.randomUUID();
    await db.collection("users").doc(uid).collection("jobs").doc(jobId).set({
      userId: uid,
      projectId,
      sceneId,
      jobType: "video",
      providerName: model || "Cloud Video Provider",
      jobStatus: "queued",
      progressPercent: 10,
      outputPath: "",
      errorMessage: "",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });

    // Forward async request to external provider
    const upstream = await fetch(videoUrl, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(process.env.VIDEO_PROVIDER_KEY ? { Authorization: `Bearer ${process.env.VIDEO_PROVIDER_KEY}` } : {})
      },
      body: JSON.stringify({ jobId, prompt, model, duration_sec, image_base64 })
    });
    const payload = await upstream.json();
    if (!upstream.ok) {
      await db.collection("users").doc(uid).collection("jobs").doc(jobId).update({
        jobStatus: "failed",
        errorMessage: JSON.stringify(payload).slice(0, 1500),
        updatedAt: FieldValue.serverTimestamp()
      });
      res.status(upstream.status).json({ error: payload });
      return;
    }

    res.status(202).json({ jobId, status: payload.status || "processing", outputUrl: payload.outputUrl || "" });
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Video job submission error" });
  }
});

// 5. GET /api/jobs/:jobId
app.get("/api/jobs/:jobId", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const uid = req.uid!;
    const jobId = String(req.params.jobId);
    const snap = await db.collection("users").doc(uid).collection("jobs").doc(jobId).get();
    if (!snap.exists) {
      res.status(404).json({ error: "Job not found" });
      return;
    }
    const data = snap.data()!;
    res.json({
      jobId,
      status: data.jobStatus,
      progressPercent: data.progressPercent,
      outputUrl: data.outputPath || "",
      error: data.errorMessage || ""
    });
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Failed to fetch job" });
  }
});

// 6. POST /api/voices/generate (Proxies Kokoro / Piper TTS server)
app.post("/api/voices/generate", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const kokoroUrl = process.env.KOKORO_TTS_URL;
    if (!kokoroUrl) {
      res.status(501).json({ error: "KOKORO_TTS_URL not configured on backend server." });
      return;
    }
    const upstream = await fetch(kokoroUrl, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(req.body)
    });
    if (!upstream.ok) {
      res.status(upstream.status).json({ error: await upstream.text() });
      return;
    }
    const audioBuf = Buffer.from(await upstream.arrayBuffer());
    res.setHeader("Content-Type", "audio/wav");
    res.send(audioBuf);
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Voice synthesis error" });
  }
});

// 7. POST /api/projects/save
app.post("/api/projects/save", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const uid = req.uid!;
    const { projectId, title, storyText, language = "en", aspectRatio = "16:9", targetDurationSec = 60 } = req.body;
    const col = db.collection("users").doc(uid).collection("projects");
    const ref = projectId ? col.doc(projectId) : col.doc();
    await ref.set({
      userId: uid,
      title: String(title || "Untitled").slice(0, 160),
      language,
      storyText: String(storyText || "").slice(0, 500000),
      aspectRatio,
      targetDurationSec: Number(targetDurationSec) || 60,
      totalDurationSec: 0,
      workflowStage: "draft",
      sceneCount: 0,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });
    res.json({ projectId: ref.id });
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Project save error" });
  }
});

// 8. POST /api/export/render
app.post("/api/export/render", requireFirebaseAuth, async (req: AuthenticatedRequest, res: Response) => {
  try {
    const uid = req.uid!;
    const { projectId } = req.body;
    if (!projectId) {
      res.status(400).json({ error: "projectId is required" });
      return;
    }
    const jobId = crypto.randomUUID();
    await db.collection("users").doc(uid).collection("jobs").doc(jobId).set({
      userId: uid,
      projectId,
      sceneId: "",
      jobType: "export",
      providerName: "Cloud FFmpeg Renderer",
      jobStatus: "queued",
      progressPercent: 0,
      outputPath: "",
      errorMessage: "",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
    res.status(202).json({ jobId, status: "queued" });
  } catch (err: unknown) {
    res.status(500).json({ error: err instanceof Error ? err.message : "Export render queue error" });
  }
});

const port = Number(process.env.PORT || 8080);
app.listen(port, () => {
  console.log(`Qazi AI Studio backend listening on port ${port}`);
});
