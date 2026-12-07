import React, { useState } from "react";
import {
  ActivityIndicator, Alert, Linking, Platform, Pressable, SafeAreaView, ScrollView,
  StatusBar, StyleSheet, Text, TextInput, View,
} from "react-native";

const base = (process.env.EXPO_PUBLIC_API_URL || (Platform.OS === "android"
  ? "http://10.0.2.2:8088" : "http://127.0.0.1:8088")).replace(/\/$/, "");
const roleNames = { student: "Студент", teacher: "Преподаватель", admin: "Администратор", manager: "Менеджер" };

async function request(path, method = "GET", data, token) {
  const response = await fetch(base + path, {
    method, headers: { "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {}) },
    body: data === undefined ? undefined : JSON.stringify(data),
  });
  if (response.status === 204) return null;
  const json = await response.json();
  if (!response.ok) throw new Error(json.error || "Запрос завершился ошибкой.");
  return json;
}

function Button({ children, onPress, secondary = false, disabled = false }) {
  return <Pressable accessibilityRole="button" onPress={onPress} disabled={disabled}
    style={[styles.button, secondary && styles.secondary, disabled && styles.disabled]}>
    <Text style={[styles.buttonText, secondary && styles.secondaryText]}>{children}</Text>
  </Pressable>;
}

function Field({ label, value, onChangeText, secret = false, multiline = false }) {
  return <View style={styles.field}>
    <Text style={styles.label}>{label}</Text>
    <TextInput accessibilityLabel={label} style={[styles.input, multiline && styles.multiline]}
      value={value} onChangeText={onChangeText} multiline={multiline} secureTextEntry={secret} autoCapitalize="none" />
  </View>;
}

function FormFields({ form, setForm, fields }) {
  return fields.map(([key, label, secret, multiline]) => <Field key={key} label={label}
    value={form[key] || ""} onChangeText={value => setForm(previous => ({ ...previous, [key]: value }))}
    secret={secret} multiline={multiline} />);
}

function Card({ children }) { return <View style={styles.card}>{children}</View>; }
function Title({ children }) { return <Text style={styles.heading}>{children}</Text>; }

export default function App() {
  const [session, setSession] = useState(null);
  const [courses, setCourses] = useState([]);
  const [screen, setScreen] = useState("courses");
  const [selected, setSelected] = useState("");
  const [form, setForm] = useState({});
  const [register, setRegister] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [analytics, setAnalytics] = useState(null);
  const [users, setUsers] = useState([]);

  const course = courses.find(item => item.id === selected);
  const user = session?.user;
  const api = (path, method, data) => request(path, method, data, session?.token);
  const begin = (page, fields = {}) => { setMessage(""); setForm(fields); setScreen(page); };
  const reload = async () => setCourses(await api("/courses"));
  const run = async action => {
    if (busy) return;
    setBusy(true);
    setMessage("");
    try { await action(); }
    catch (error) { setMessage(error.message || "Проверьте соединение с учебным сервером."); }
    finally { setBusy(false); }
  };
  const signIn = (email, password) => run(async () => {
    const logged = await request("/login", "POST", { email, password });
    const catalog = await request("/courses", "GET", undefined, logged.token);
    setSession(logged);
    setCourses(catalog);
    begin("courses");
  });
  const mutate = (path, method, data, page = "detail") => run(async () => {
    await api(path, method, data);
    await reload();
    begin(page);
  });
  const confirm = (title, action) => Alert.alert(title, "Это действие нельзя отменить.", [
    { text: "Отмена", style: "cancel" }, { text: "Удалить", style: "destructive", onPress: action },
  ]);

  let content;
  if (!session) {
    content = <Card>
      <Title>{register ? "Регистрация" : "Вход"}</Title>
      <FormFields form={form} setForm={setForm} fields={[
        ...(register ? [["name", "ФИО"], ["phone", "Телефон"]] : []),
        ["email", "Электронная почта"], ["password", "Пароль", true],
      ]} />
      <Button disabled={busy} onPress={() => register ? run(async () => {
        await request("/register", "POST", form);
        setRegister(false);
        setForm({ email: form.email });
        setMessage("Аккаунт создан. Войдите с вашим паролем.");
      }) : signIn(form.email, form.password)}>{register ? "Создать аккаунт" : "Войти"}</Button>
      <Button secondary onPress={() => { setRegister(!register); setMessage(""); }}>
        {register ? "Уже есть аккаунт" : "Зарегистрироваться"}
      </Button>
    </Card>;
  } else if (screen === "profile") {
    content = <Card>
      <Title>Профиль</Title>
      <Text>{user.email} · {roleNames[user.role]}</Text>
      <FormFields form={form} setForm={setForm} fields={[["name", "ФИО"], ["phone", "Телефон"]]} />
      <Button disabled={busy} onPress={() => run(async () => {
        const saved = await api("/profile", "PATCH", form);
        setSession({ ...session, user: saved });
        setMessage("Профиль сохранён.");
      })}>Сохранить</Button>
    </Card>;
  } else if (screen === "analytics" && analytics) {
    content = <Card>
      <Title>Аналитика</Title>
      <Text>Курсов: {analytics.courses.length}{analytics.users === null ? "" : " · Пользователей: " + analytics.users}</Text>
      {analytics.courses.map((item, index) => <View key={index} style={styles.lesson}>
        <Text style={styles.label}>{item.title}</Text>
        <Text>{item.section} · {item.group} · Записались: {item.enrolled} · Завершили: {item.completed}</Text>
      </View>)}
    </Card>;
  } else if (screen === "users") {
    content = <Card><Title>Пользователи</Title>
      {users.filter(item => item.id !== user.id).map(item =>
        <Button secondary key={item.id} onPress={() => begin("user", item)}>{item.name} · {roleNames[item.role]}</Button>)}
    </Card>;
  } else if (screen === "user") {
    content = <Card><Title>{form.name}</Title><Text>{form.email}</Text>
      <View style={styles.row}>{Object.keys(roleNames).map(role =>
        <Button key={role} secondary={form.role !== role}
          onPress={() => setForm(previous => ({ ...previous, role }))}>{roleNames[role]}</Button>)}</View>
      {form.role === "manager" && <FormFields form={form} setForm={setForm} fields={[["group", "Группа"]]} />}
      <Button secondary onPress={() => setForm(previous => ({ ...previous, blocked: !previous.blocked }))}>
        {form.blocked ? "Аккаунт заблокирован" : "Аккаунт активен"}
      </Button>
      <FormFields form={form} setForm={setForm} fields={[["newPassword", "Новый пароль (при сбросе)", true]]} />
      <Button disabled={busy} onPress={() => run(async () => {
        await api("/users/" + form.id, "PATCH", form);
        setUsers(await api("/users"));
        begin("users");
      })}>Сохранить</Button>
    </Card>;
  } else if (screen === "editCourse") {
    content = <Card><Title>{form.id ? "Редактировать курс" : "Новый курс"}</Title>
      <FormFields form={form} setForm={setForm} fields={[["title", "Название"], ["section", "Раздел"], ["group", "Группа"]]} />
      {!!form.id && <Button secondary onPress={() => setForm(previous => ({ ...previous, archived: !previous.archived }))}>
        {form.archived ? "В архиве" : "Активный курс"}
      </Button>}
      <Button disabled={busy} onPress={() => mutate(form.id ? "/courses/" + form.id : "/courses",
        form.id ? "PATCH" : "POST", form, form.id ? "detail" : "courses")}>Сохранить</Button>
    </Card>;
  } else if (screen === "editLesson" && course) {
    content = <Card><Title>{form.id ? "Редактировать урок" : "Новый урок"}</Title>
      <FormFields form={form} setForm={setForm} fields={[["topic", "Тема"], ["title", "Название урока"]]} />
      <View style={styles.row}>{["text", "video"].map(type =>
        <Button key={type} secondary={form.type !== type} onPress={() => setForm(p => ({ ...p, type, content: "" }))}>
          {type === "text" ? "Текст" : "Видео"}
        </Button>)}</View>
      <FormFields form={form} setForm={setForm} fields={[["content", form.type === "video" ? "HTTPS-ссылка" : "Текст урока", false, true]]} />
      <Button disabled={busy} onPress={() => mutate("/courses/" + course.id + "/lessons" + (form.id ? "/" + form.id : ""),
        form.id ? "PATCH" : "POST", form)}>Сохранить</Button>
    </Card>;
  } else if (screen === "detail" && course) {
    content = <Card>
      <Title>{course.title}</Title>
      <Text>{course.section} · {course.group} · Уроков: {course.lessonCount}</Text>
      {course.enrolled && <Text>Выполнено: {course.done.length} из {course.lessonCount}</Text>}
      {!course.enrolled && user.role === "student" && <Button disabled={busy}
        onPress={() => mutate("/courses/" + course.id + "/enroll", "POST")}>Записаться</Button>}
      {course.canEdit && <View style={styles.row}>
        <Button secondary onPress={() => begin("editCourse", course)}>Редактировать курс</Button>
        <Button onPress={() => begin("editLesson", { type: "text" })}>Добавить урок</Button>
        <Button secondary onPress={() => confirm("Удалить курс?", () =>
          mutate("/courses/" + course.id, "DELETE", undefined, "courses"))}>Удалить курс</Button>
      </View>}
      {course.lessons.map(lesson => <View key={lesson.id} style={styles.lesson}>
        <Text style={styles.label}>{lesson.topic} · {lesson.title}</Text>
        {lesson.type === "text" ? <Text style={styles.body}>{lesson.content}</Text>
          : <Button secondary onPress={() => run(() => Linking.openURL(lesson.content))}>Открыть видео</Button>}
        {course.enrolled && !course.done.includes(lesson.id) && <Button disabled={busy} secondary
          onPress={() => mutate("/courses/" + course.id + "/complete/" + lesson.id, "POST")}>Отметить выполненным</Button>}
        {course.canEdit && <View style={styles.row}>
          <Button secondary onPress={() => begin("editLesson", lesson)}>Изменить урок</Button>
          <Button secondary onPress={() => confirm("Удалить урок?", () =>
            mutate("/courses/" + course.id + "/lessons/" + lesson.id, "DELETE"))}>Удалить урок</Button>
        </View>}
      </View>)}
    </Card>;
  } else {
    const groups = [...new Set(courses.map(item => item.section + " · " + item.group))];
    content = <>
      <Title>Каталог курсов</Title>
      {["admin", "teacher"].includes(user.role) && <Button onPress={() => begin("editCourse")}>Создать курс</Button>}
      {!courses.length && <Text>Курсов пока нет.</Text>}
      {groups.map(group => <Card key={group}><Text style={styles.label}>{group}</Text>
        {courses.filter(item => item.section + " · " + item.group === group).map(item =>
          <Button secondary key={item.id} onPress={() => { setSelected(item.id); begin("detail"); }}>
            {item.title}{item.archived ? " · архив" : ""}
          </Button>)}
      </Card>)}
    </>;
  }

  return <SafeAreaView style={styles.safe}>
    <StatusBar barStyle="dark-content" />
    <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
      <Text style={styles.brand}>Учебные курсы</Text>
      {user && <><Text style={styles.role}>{user.name} · {roleNames[user.role]}</Text>
        <View style={styles.row}>
          <Button secondary onPress={() => begin("courses")}>Курсы</Button>
          <Button secondary onPress={() => begin("profile", user)}>Профиль</Button>
          {["admin", "manager"].includes(user.role) && <Button secondary onPress={() => run(async () => {
            setAnalytics(await api("/analytics")); begin("analytics");
          })}>Аналитика</Button>}
          {user.role === "admin" && <Button secondary onPress={() => run(async () => {
            setUsers(await api("/users")); begin("users");
          })}>Пользователи</Button>}
          <Button secondary onPress={() => run(async () => { await api("/logout", "POST"); setSession(null); begin("courses"); })}>Выйти</Button>
        </View>
      </>}
      {busy && <ActivityIndicator color="#344b99" />}
      {!!message && <Text accessibilityLiveRegion="polite" style={styles.message}>{message}</Text>}
      {content}
    </ScrollView>
  </SafeAreaView>;
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: "#f4f6fb", paddingTop: Platform.OS === "android" ? StatusBar.currentHeight : 0 },
  container: { padding: 18, gap: 12, maxWidth: 680, width: "100%", alignSelf: "center" },
  brand: { color: "#17234e", fontSize: 34, fontWeight: "800" },
  role: { color: "#455386", fontSize: 14 },
  heading: { fontSize: 22, color: "#17234e", fontWeight: "700" },
  card: { backgroundColor: "#fff", borderColor: "#d9e0f2", borderWidth: 1, borderRadius: 16, padding: 16, gap: 12 },
  field: { gap: 5 },
  label: { fontWeight: "700", color: "#263459" },
  input: { borderColor: "#aeb9d5", borderWidth: 1, borderRadius: 9, color: "#17234e", padding: 11 },
  multiline: { minHeight: 86, textAlignVertical: "top" },
  row: { flexDirection: "row", flexWrap: "wrap", gap: 8 },
  button: { backgroundColor: "#344b99", paddingHorizontal: 13, paddingVertical: 10, borderRadius: 9 },
  secondary: { backgroundColor: "#e8edfb" },
  disabled: { opacity: 0.45 },
  buttonText: { color: "#fff", fontWeight: "700", textAlign: "center" },
  secondaryText: { color: "#263a79" },
  message: { color: "#753d24", backgroundColor: "#fff0de", padding: 12, borderRadius: 8 },
  lesson: { borderTopColor: "#d9e0f2", borderTopWidth: 1, paddingTop: 12, gap: 8 },
  body: { fontSize: 16, lineHeight: 24, color: "#263459" },
});
