package edu.practice.mobile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun ProfileScreen() {
    PracticePage("Визитка") { inset ->
        Column(Modifier.padding(inset).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.avatar), "Иллюстрация профиля",
                Modifier.size(128.dp).clip(RoundedCornerShape(28.dp)), contentScale = ContentScale.Crop)
            Text("Бақытжанұлы Болатбек", style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Text("Студент · CS-302", color = MaterialTheme.colorScheme.primary)
            ElevatedCard(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Почта")
                        Text("bolatbek@gmail.com")
                    }
                    HorizontalDivider()
                    Text("Увлечения", style = MaterialTheme.typography.titleMedium)
                    Text("Мобильная разработка, чтение и фотография")
                }
            }
        }
    }
}

data class BookItem(val title: String, val author: String, val year: Int, val detailedInfo: String, @DrawableRes val cover: Int)

private val books = listOf(
    BookItem("Гордость и предубеждение", "Джейн Остин", 1813, "Элизабет Беннет пересматривает первые впечатления о людях, пока её семья пытается устроить будущее сестёр.", R.drawable.book_01),
    BookItem("Франкенштейн", "Мэри Шелли", 1818, "История учёного и созданного им существа ставит вопрос об ответственности за последствия эксперимента.", R.drawable.book_02),
    BookItem("Джейн Эйр", "Шарлотта Бронте", 1847, "Гувернантка ищет независимость и сталкивается с тайной поместья Торнфилд.", R.drawable.book_03),
    BookItem("Алиса в Стране чудес", "Льюис Кэрролл", 1865, "Падение в кроличью нору превращает знакомый мир в череду логических и языковых парадоксов.", R.drawable.book_04),
    BookItem("Маленькие женщины", "Луиза Мэй Олкотт", 1868, "Четыре сестры взрослеют и ищут своё место в мире на фоне Гражданской войны в США.", R.drawable.book_05),
    BookItem("Вокруг света за 80 дней", "Жюль Верн", 1873, "Филеас Фогг и Паспарту пытаются выиграть пари, совершив кругосветное путешествие.", R.drawable.book_06),
    BookItem("Остров сокровищ", "Роберт Льюис Стивенсон", 1883, "Карта спрятанного клада вовлекает Джима Хокинса в морское приключение.", R.drawable.book_07),
    BookItem("Машина времени", "Герберт Уэллс", 1895, "Путешественник переносится в далёкое будущее и наблюдает последствия развития общества.", R.drawable.book_08),
    BookItem("Маленький принц", "Антуан де Сент-Экзюпери", 1943, "Лётчик встречает в пустыне мальчика, который рассказывает о планетах, дружбе и ответственности.", R.drawable.book_09),
    BookItem("Старик и море", "Эрнест Хемингуэй", 1952, "Пожилой рыбак выходит в море и оказывается перед испытанием, требующим стойкости.", R.drawable.book_10)
)

@Composable
private fun BookPicture(@DrawableRes image: Int, description: String, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        Image(painterResource(image), description, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionScreen() {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var details by rememberSaveable { mutableStateOf(false) }
    PracticePage("Коллекция книг") { inset ->
        val book = books.getOrNull(index)
        if (book == null) {
            EmptyMessage("Коллекция пуста", Modifier.padding(inset))
        } else {
            Column(Modifier.padding(inset).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BookPicture(book.cover, "Обложка: ${book.title}", Modifier.widthIn(max = 540.dp).fillMaxWidth().height(230.dp)
                    .combinedClickable(onClick = { details = true }, onLongClick = { details = true },
                        onLongClickLabel = "Читать описание"))
                Text(book.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text("${book.author} · ${book.year}", style = MaterialTheme.typography.titleMedium)
                Text("${index + 1} / ${books.size} · Удерживайте обложку для описания",
                    textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(enabled = index > 0, onClick = { index-- }) { Text("Предыдущий") }
                    Button(enabled = index < books.lastIndex, onClick = { index++ }) { Text("Следующий") }
                }
            }
            if (details) AlertDialog(onDismissRequest = { details = false },
                title = { Text(book.title) }, text = { Text(book.detailedInfo) },
                confirmButton = { TextButton(onClick = { details = false }) { Text("Закрыть") } })
        }
    }
}

data class BookFact(val title: String, val text: String, @DrawableRes val image: Int)

@Composable
fun FactsScreen() {
    var grid by rememberSaveable { mutableStateOf(false) }
    var columns by rememberSaveable { mutableIntStateOf(2) }
    PracticePage("30 книжных фактов", action = {
        if (grid) TextButton(onClick = { columns = if (columns == 2) 3 else 2 }) { Text("$columns столбца") }
        TextButton(onClick = { grid = !grid }) { Text(if (grid) "Список" else "Сетка") }
    }) { inset ->
        if (grid) {
            LazyVerticalGrid(GridCells.Fixed(columns), Modifier.padding(inset),
                contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(facts) { index, fact -> FactCard(index, fact) }
            }
        } else {
            LazyColumn(Modifier.padding(inset), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(facts.indices.toList()) { index -> FactCard(index, facts[index]) }
            }
        }
    }
}

@Composable
private fun FactCard(index: Int, fact: BookFact) {
    ElevatedCard {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${index + 1} апреля", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            BookPicture(fact.image, "Иллюстрация: ${fact.title}", Modifier.fillMaxWidth().height(168.dp))
            Text(fact.title, style = MaterialTheme.typography.titleMedium)
            Text(fact.text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private val facts = listOf(
    BookFact("Подвижный набор", "Би Шэн использовал отдельные керамические литеры в Китае в XI веке. Их можно было переставлять для печати разных страниц.", R.drawable.fact_01),
    BookFact("Библия Гутенберга", "Издание 1450-х годов известно как 42-строчная Библия. Набор и оформление имитировали престижные рукописные книги.", R.drawable.fact_02),
    BookFact("Кодекс", "Сшитые листы образуют кодекс. В отличие от свитка, его удобно раскрывать на нужной странице.", R.drawable.fact_03),
    BookFact("Палимпсест", "Дорогой пергамент иногда использовали повторно, счищая прежний текст. Современная съёмка помогает прочесть нижний слой.", R.drawable.fact_04),
    BookFact("Инкунабулы", "Так называют европейские издания, напечатанные до 1501 года. Многие сохраняют признаки рукописной вёрстки.", R.drawable.fact_05),
    BookFact("Альд Мануций", "Венецианский издатель популяризировал компактные печатные издания классических произведений.", R.drawable.fact_06),
    BookFact("Курсив", "Ранний печатный курсив разработал Франческо Гриффо для издательского предприятия Альда Мануция.", R.drawable.fact_07),
    BookFact("Иллюминация", "Рукописные страницы украшали цветными миниатюрами, орнаментом и иногда сусальным золотом.", R.drawable.fact_08),
    BookFact("Буквица", "Крупная первая буква раздела отделяет начало текста. В рукописях буквицы могли содержать целую миниатюру.", R.drawable.fact_09),
    BookFact("Колофон", "Выходные сведения иногда помещали в конце книги. Колофон может сообщать место печати, дату и имя печатника.", R.drawable.fact_10),
    BookFact("Экслибрис", "Наклейка с именем или знаком владельца помогает проследить историю конкретного экземпляра книги.", R.drawable.fact_11),
    BookFact("Маргиналии", "Заметки на полях фиксируют реакцию читателя и могут сохранять сведения о чтении в прошлые эпохи.", R.drawable.fact_12),
    BookFact("Суперобложка", "Съёмная бумажная обложка защищает переплёт и даёт отдельную поверхность для иллюстрации и аннотации.", R.drawable.fact_13),
    BookFact("Форзац", "Форзац соединяет книжный блок с переплётной крышкой. Его иногда печатают с картой или орнаментом.", R.drawable.fact_14),
    BookFact("Тираж", "Тираж — число экземпляров, произведённых в рамках определённого выпуска или печати.", R.drawable.fact_15),
    BookFact("ISBN", "Международный номер идентифицирует конкретное книжное издание. Твёрдый переплёт и электронная версия обычно имеют разные номера.", R.drawable.fact_16),
    BookFact("Оглавление", "Оглавление отражает порядок разделов, а предметный указатель помогает искать темы по алфавиту.", R.drawable.fact_17),
    BookFact("Иллюстрации к Алисе", "Джон Тенниел создал знаменитые рисунки для первого издания «Алисы в Стране чудес».", R.drawable.fact_18),
    BookFact("История Франкенштейна", "Роман вышел анонимно в 1818 году. Позднее Мэри Шелли переработала его для издания 1831 года.", R.drawable.fact_19),
    BookFact("Псевдоним Бронте", "Первое издание «Джейн Эйр» подписано именем Каррер Белл, литературным псевдонимом Шарлотты Бронте.", R.drawable.fact_20),
    BookFact("Остин и анонимность", "Первое издание «Гордости и предубеждения» указывало автора через ссылку на её предыдущую книгу, а не по имени.", R.drawable.fact_21),
    BookFact("Карта сокровищ", "Стивенсон связывал возникновение «Острова сокровищ» с картой вымышленного острова.", R.drawable.fact_22),
    BookFact("Книга частями", "Публикация романов в журналах по частям была распространена в XIX веке и влияла на композицию глав.", R.drawable.fact_23),
    BookFact("Два тома «Дон Кихота»", "Первую часть Сервантес выпустил в 1605 году, а вторую — в 1615 году.", R.drawable.fact_24),
    BookFact("Читательский формуляр", "Библиотечный формуляр фиксировал выдачу экземпляра, сроки и возврат книги до распространения электронных каталогов.", R.drawable.fact_25),
    BookFact("Шрифт Брайля", "Система выпуклых точек позволяет читать на ощупь. Книги на Брайле требуют специальной технологии печати.", R.drawable.fact_26),
    BookFact("EPUB", "Формат EPUB поддерживает перетекание текста, чтобы книга подстраивалась под экран и размер шрифта.", R.drawable.fact_27),
    BookFact("Оцифровка", "Сканирование создаёт изображение страницы, а распознавание текста делает содержание доступным для поиска.", R.drawable.fact_28),
    BookFact("Книжные реставраторы", "При реставрации повреждённых книг учитывают состав бумаги, устойчивость чернил и обратимость вмешательства.", R.drawable.fact_29),
    BookFact("Обязательный экземпляр", "В ряде стран экземпляры новых изданий поступают в определённые библиотеки, способствуя сохранению печатного наследия.", R.drawable.fact_30)
)
