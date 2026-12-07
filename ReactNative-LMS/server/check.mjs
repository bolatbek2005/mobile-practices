import { spawn } from "node:child_process";
import { mkdtemp, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import assert from "node:assert/strict";

const folder = await mkdtemp(join(tmpdir(), "lms-test-"));
const child = spawn(process.execPath, [new URL("./index.mjs", import.meta.url).pathname],
  { env: { ...process.env, PORT: "0", LMS_HOST: "127.0.0.1", LMS_DB: join(folder, "lms.json"),
    LMS_ADMIN_PASSWORD: "AdminDemo2026", LMS_TEACHER_PASSWORD: "TeacherDemo2026" }, stdio: ["ignore", "pipe", "inherit"] });
const port = await new Promise((resolve, reject) => {
  child.once("exit", code => reject(new Error("Сервер завершился: " + code)));
  child.stdout.once("data", chunk => resolve(JSON.parse(chunk.toString().split("LMS API: ")[1]).port));
});
const url = "http://127.0.0.1:" + port;

async function call(method, path, status, body, token) {
  const response = await fetch(url + path, { method,
    headers: { "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {}) },
    body: body ? JSON.stringify(body) : undefined });
  assert.equal(response.status, status, path);
  return status === 204 ? undefined : response.json();
}
async function login(email, password) {
  return (await call("POST", "/login", 200, { email, password })).token;
}

try {
  await call("GET", "/courses", 401);
  const student = await call("POST", "/register", 201, {
    email: "student@example.com", name: "Студент", password: "TestPass2026", role: "admin",
  });
  assert.equal(student.role, "student");
  assert.equal(student.hash, undefined);
  const token = await login(student.email, "TestPass2026");
  const teacher = await login("teacher@example.com", "TeacherDemo2026");
  const admin = await login("admin@example.com", "AdminDemo2026");
  await call("POST", "/courses", 403, { title: "Без прав", section: "X", group: "X" }, token);
  const course = await call("POST", "/courses", 201, { title: "Курс", section: "Android", group: "A" }, teacher);
  const lesson = await call("POST", "/courses/" + course.id + "/lessons", 201,
    { title: "Урок", topic: "Compose", type: "text", content: "Материал" }, teacher);
  assert.equal((await call("GET", "/courses", 200, null, token)).find(item => item.id === course.id).lessons.length, 0);
  await call("POST", "/courses/" + course.id + "/enroll", 204, null, token);
  await call("POST", "/courses/" + course.id + "/complete/" + lesson.id, 204, null, token);
  assert.equal((await call("GET", "/analytics", 200, null, admin)).courses.find(item => item.title === "Курс").completed, 1);
  assert.equal((await call("PATCH", "/profile", 200, { name: "Новое имя" }, token)).name, "Новое имя");
  await call("PATCH", "/users/" + student.id, 200, { role: "manager", group: "A" }, admin);
  assert.equal((await call("GET", "/analytics", 200, null, token)).courses.length, 1);
  await call("DELETE", "/courses/" + course.id, 204, null, teacher);
  await call("PATCH", "/users/" + student.id, 200, { role: "student", newPassword: "NewTest2026" }, admin);
  await call("GET", "/courses", 401, null, token);
  const refreshed = await login(student.email, "NewTest2026");
  await call("POST", "/logout", 204, null, refreshed);
  await call("GET", "/courses", 401, null, refreshed);
  console.log("LMS: регистрация, вход, роли, профиль, курс, урок, прогресс, аналитика, удаление, сброс пароля и выход — OK.");
} finally {
  child.kill();
  await new Promise(resolve => child.once("exit", resolve));
  await rm(folder, { recursive: true, force: true });
}
