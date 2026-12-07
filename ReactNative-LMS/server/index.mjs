import { createServer } from "node:http";
import { randomBytes, randomUUID, scryptSync, timingSafeEqual } from "node:crypto";
import { mkdirSync, readFileSync, writeFileSync, renameSync } from "node:fs";
import { dirname } from "node:path";
import { fileURLToPath } from "node:url";

const database = process.env.LMS_DB || fileURLToPath(new URL("./data/lms.json", import.meta.url));
const roles = ["student", "teacher", "admin", "manager"];
const sessions = new Map();

function passwordHash(password, salt = randomBytes(16).toString("hex")) {
  return salt + ":" + scryptSync(password, salt, 64).toString("hex");
}

function passwordMatches(password, stored) {
  const [salt, expected] = stored.split(":");
  return timingSafeEqual(Buffer.from(expected, "hex"), Buffer.from(passwordHash(password, salt).split(":")[1], "hex"));
}

function userRecord(role, email, name, password, phone = "") {
  return { id: randomUUID(), email, name, phone, role, hash: passwordHash(password) };
}

function seed() {
  const teacher = userRecord("teacher", "teacher@example.com", "Демо-преподаватель", process.env.LMS_TEACHER_PASSWORD || "TeacherDemo2026");
  const admin = userRecord("admin", "admin@example.com", "Демо-администратор", process.env.LMS_ADMIN_PASSWORD || "AdminDemo2026");
  return {
    users: [teacher, admin],
    courses: [{
      id: randomUUID(), owner: teacher.id, title: "Основы мобильной разработки",
      section: "Разработка", group: "CS-302", archived: false,
      lessons: [{ id: randomUUID(), topic: "Интерфейс", title: "Первый экран", type: "text",
        content: "Интерфейс приложения строится из компонентов. Начните с заголовка, текста и кнопки. Разделите состояние и отображение." }],
    }],
    enrollments: [],
  };
}

function diskWrite(data) {
  mkdirSync(dirname(database), { recursive: true, mode: 0o700 });
  const temporary = database + ".tmp";
  writeFileSync(temporary, JSON.stringify(data, null, 2), { mode: 0o600 });
  renameSync(temporary, database);
}

let db;
try { db = JSON.parse(readFileSync(database, "utf8")); }
catch (error) {
  if (error.code !== "ENOENT") throw error;
  db = seed();
  diskWrite(db);
}

function update(change) {
  const next = structuredClone(db);
  const response = change(next);
  diskWrite(next);
  db = next;
  return response;
}

const publicUser = ({ hash, ...user }) => user;
const fail = (status, message) => { throw Object.assign(new Error(message), { status }); };
function required(value, label, limit = 160) {
  if (typeof value !== "string" || !value.trim() || value.trim().length > limit) fail(400, "Проверьте поле «" + label + "».");
  return value.trim();
}
function emailAddress(value) {
  const email = required(value, "Email", 254).toLowerCase();
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) fail(400, "Некорректный email.");
  return email;
}
function getPassword(value) {
  if (typeof value !== "string" || value.length < 8 || value.length > 128) fail(400, "Пароль должен содержать от 8 до 128 символов.");
  return value;
}
function canEdit(user, course) {
  return user.role === "admin" || (user.role === "teacher" && user.id === course.owner) ||
    (user.role === "manager" && user.group && user.group === course.group);
}
function metrics(course, enrollments) {
  const rows = enrollments.filter(row => row.course === course.id);
  const completed = rows.filter(row => course.lessons.length > 0 && course.lessons.every(lesson => row.done.includes(lesson.id))).length;
  return { title: course.title, section: course.section, group: course.group, enrolled: rows.length, completed };
}

async function jsonBody(req) {
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > 64 * 1024) fail(413, "Запрос слишком большой.");
    chunks.push(chunk);
  }
  try {
    const value = JSON.parse(Buffer.concat(chunks).toString() || "{}");
    if (!value || typeof value !== "object" || Array.isArray(value)) throw new Error();
    return value;
  } catch { fail(400, "Некорректный JSON."); }
}

function auth(req) {
  const token = /^Bearer ([a-f0-9]{64})$/.exec(req.headers.authorization || "")?.[1];
  const session = sessions.get(token);
  if (!session || session.expires < Date.now()) {
    sessions.delete(token);
    fail(401, "Войдите в аккаунт.");
  }
  const user = db.users.find(item => item.id === session.user);
  if (!user || user.blocked) fail(403, "Аккаунт недоступен.");
  return { token, user };
}
function courseFields(body) {
  return { title: required(body.title, "Название"), section: required(body.section, "Раздел"),
    group: required(body.group, "Группа", 60) };
}
function lessonFields(body) {
  if (!["text", "video"].includes(body.type)) fail(400, "Выберите текст или видео.");
  const content = required(body.content, "Материал", 10000);
  if (body.type === "video") {
    let url;
    try { url = new URL(content); } catch { fail(400, "Укажите HTTPS-ссылку на видео."); }
    if (url.protocol !== "https:") fail(400, "Укажите HTTPS-ссылку на видео.");
  }
  return { title: required(body.title, "Название урока"), topic: required(body.topic, "Тема"),
    type: body.type, content };
}

async function route(req) {
  const method = req.method;
  const path = new URL(req.url, "http://localhost").pathname;
  const body = ["POST", "PUT", "PATCH"].includes(method) ? await jsonBody(req) : {};
  if (method === "GET" && path === "/health") return [200, { status: "ok" }];

  if (method === "POST" && path === "/register") {
    const email = emailAddress(body.email);
    const name = required(body.name, "Имя");
    const phone = typeof body.phone === "string" ? body.phone.trim().slice(0, 35) : "";
    if (db.users.some(user => user.email === email)) fail(409, "Email уже используется.");
    const user = userRecord("student", email, name, getPassword(body.password), phone);
    return [201, update(next => { next.users.push(user); return publicUser(user); })];
  }
  if (method === "POST" && path === "/login") {
    const email = emailAddress(body.email);
    const password = getPassword(body.password);
    const user = db.users.find(item => item.email === email);
    if (!user || !passwordMatches(password, user.hash) || user.blocked) fail(401, "Не удалось войти.");
    const now = Date.now();
    for (const [key, session] of sessions) if (session.expires < now) sessions.delete(key);
    const token = randomBytes(32).toString("hex");
    sessions.set(token, { user: user.id, expires: now + 12 * 3600 * 1000 });
    return [200, { token, user: publicUser(user) }];
  }

  const { token, user } = auth(req);
  if (method === "POST" && path === "/logout") {
    sessions.delete(token);
    return [204, null];
  }
  if (method === "PATCH" && path === "/profile") {
    const name = required(body.name, "Имя");
    const phone = typeof body.phone === "string" ? body.phone.trim().slice(0, 35) : user.phone;
    return [200, update(next => {
      const saved = next.users.find(item => item.id === user.id);
      Object.assign(saved, { name, phone });
      return publicUser(saved);
    })];
  }
  if (method === "GET" && path === "/courses") {
    return [200, db.courses.filter(course => !course.archived || canEdit(user, course)).map(course => {
      const enrollment = db.enrollments.find(row => row.course === course.id && row.user === user.id);
      const { lessons, ...summary } = course;
      return { ...summary, lessons: enrollment || canEdit(user, course) ? lessons : [],
        lessonCount: lessons.length, enrolled: !!enrollment, done: enrollment?.done || [], canEdit: !!canEdit(user, course) };
    })];
  }
  if (method === "POST" && path === "/courses") {
    if (!["admin", "teacher"].includes(user.role)) fail(403, "Недостаточно прав.");
    const course = { ...courseFields(body), id: randomUUID(), owner: user.id, archived: false, lessons: [] };
    return [201, update(next => { next.courses.push(course); return course; })];
  }
  if (method === "GET" && path === "/analytics") {
    if (!["admin", "manager"].includes(user.role)) fail(403, "Недостаточно прав.");
    const courses = db.courses.filter(course => user.role === "admin" || canEdit(user, course));
    return [200, { users: user.role === "admin" ? db.users.length : null,
      courses: courses.map(course => metrics(course, db.enrollments)) }];
  }
  if (method === "GET" && path === "/users" && user.role === "admin") return [200, db.users.map(publicUser)];
  const userPath = /^\/users\/([a-f0-9-]+)$/.exec(path);
  if (method === "PATCH" && userPath) {
    if (user.role !== "admin" || user.id === userPath[1]) fail(403, "Недостаточно прав.");
    if (!roles.includes(body.role)) fail(400, "Неизвестная роль.");
    const group = body.role === "manager" ? required(body.group, "Группа", 60) : "";
    const hash = body.newPassword ? passwordHash(getPassword(body.newPassword)) : null;
    const savedUser = update(next => {
      const saved = next.users.find(item => item.id === userPath[1]);
      if (!saved) fail(404, "Пользователь не найден.");
      Object.assign(saved, { role: body.role, blocked: body.blocked === true, group });
      if (hash) saved.hash = hash;
      return publicUser(saved);
    });
    if (hash || savedUser.blocked) {
      for (const [key, session] of sessions) if (session.user === savedUser.id) sessions.delete(key);
    }
    return [200, savedUser];
  }
  const match = /^\/courses\/([a-f0-9-]+)(?:\/(enroll|lessons|complete)(?:\/([a-f0-9-]+))?)?$/.exec(path);
  if (!match) fail(404, "Маршрут не найден.");
  const [, id, action, lessonId] = match;
  const course = db.courses.find(item => item.id === id);
  if (!course || (course.archived && !canEdit(user, course))) fail(404, "Курс не найден.");
  const enroll = next => next.enrollments.find(item => item.user === user.id && item.course === id);
  const edit = mutation => {
    if (!canEdit(user, course)) fail(403, "Недостаточно прав.");
    return update(next => mutation(next.courses.find(item => item.id === id), next));
  };

  if (method === "POST" && action === "enroll" && !lessonId) {
    if (user.role !== "student") fail(403, "Запись доступна студентам.");
    if (!enroll(db)) update(next => next.enrollments.push({ user: user.id, course: id, done: [] }));
    return [204, null];
  }
  if (method === "POST" && action === "complete" && lessonId) {
    if (!course.lessons.some(lesson => lesson.id === lessonId)) fail(404, "Урок не найден.");
    if (!enroll(db)) fail(403, "Сначала запишитесь на курс.");
    update(next => {
      const row = enroll(next);
      if (!row.done.includes(lessonId)) row.done.push(lessonId);
    });
    return [204, null];
  }
  if (!action && method === "PATCH") {
    return [200, edit(target => Object.assign(target, courseFields(body), { archived: body.archived === true }))];
  }
  if (!action && method === "DELETE") {
    edit((target, next) => {
      next.courses = next.courses.filter(item => item.id !== id);
      next.enrollments = next.enrollments.filter(item => item.course !== id);
    });
    return [204, null];
  }
  if (action === "lessons" && method === "POST" && !lessonId) {
    const lesson = { id: randomUUID(), ...lessonFields(body) };
    edit(target => target.lessons.push(lesson));
    return [201, lesson];
  }
  if (action === "lessons" && lessonId && ["PATCH", "DELETE"].includes(method)) {
    edit((target, next) => {
      const lesson = target.lessons.find(item => item.id === lessonId);
      if (!lesson) fail(404, "Урок не найден.");
      if (method === "PATCH") Object.assign(lesson, lessonFields(body));
      else {
        target.lessons = target.lessons.filter(item => item.id !== lessonId);
        for (const row of next.enrollments.filter(row => row.course === id)) row.done = row.done.filter(item => item !== lessonId);
      }
    });
    return [204, null];
  }
  fail(404, "Маршрут не найден.");
}

const server = createServer(async (req, res) => {
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  try {
    const [status, body] = await route(req);
    res.writeHead(status).end(body === null ? undefined : JSON.stringify(body));
  } catch (error) {
    if (!error.status) console.error(error);
    res.writeHead(error.status || 500).end(JSON.stringify({ error: error.status ? error.message : "Ошибка сервера." }));
  }
});

server.listen(Number(process.env.PORT || 8088), process.env.LMS_HOST || "127.0.0.1", () =>
  console.log("LMS API: " + JSON.stringify(server.address())));
