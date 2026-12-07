package edu.practice.mobile

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Entity(tableName = "genres", indices = [Index(value = ["name"], unique = true)])
data class Genre(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(tableName = "books", foreignKeys = [ForeignKey(entity = Genre::class,
    parentColumns = ["id"], childColumns = ["genreId"], onDelete = ForeignKey.RESTRICT)], indices = [Index("genreId")])
data class SavedBook(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String,
    val description: String, val createdAt: Long = System.currentTimeMillis(), val genreId: Long,
    val author: String, val year: Int, val pages: Int)

data class BookWithGenre(@Embedded val book: SavedBook, val genreName: String)

@Dao
interface LibraryDao {
    @Query("SELECT books.*, genres.name AS genreName FROM books JOIN genres ON books.genreId=genres.id ORDER BY books.id DESC")
    fun books(): Flow<List<BookWithGenre>>

    @Query("SELECT * FROM genres ORDER BY name") fun genres(): Flow<List<Genre>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertGenres(genres: List<Genre>)
    @Insert suspend fun insert(book: SavedBook): Long
    @Update suspend fun update(book: SavedBook): Int
    @Delete suspend fun delete(book: SavedBook): Int
}

@Database(entities = [Genre::class, SavedBook::class], version = 1, exportSchema = false)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    companion object {
        @Volatile private var instance: LibraryDatabase? = null
        fun get(app: Application): LibraryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(app, LibraryDatabase::class.java, "reading-library.db")
                .build().also { instance = it }
        }
    }
}

data class LibraryState(val books: List<BookWithGenre> = emptyList(), val genres: List<Genre> = emptyList(),
    val ready: Boolean = false, val error: String? = null)

class LibraryModel(app: Application) : AndroidViewModel(app) {
    private val dao = LibraryDatabase.get(app).library()
    private val refresh = MutableStateFlow(0)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val data = refresh.flatMapLatest {
        flow {
            emit(LibraryState())
            dao.insertGenres(listOf("Роман", "Фантастика", "Научпоп", "Учебная литература").map { Genre(name = it) })
            emitAll(combine(dao.books(), dao.genres()) { books, genres -> LibraryState(books, genres, true) })
        }.catch { emit(LibraryState(error = "Не удалось открыть библиотеку.")) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryState())

    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun reload() { refresh.value++ }
    fun clearError() { error = null }

    fun save(book: SavedBook, done: (Long) -> Unit) = transact {
        val id = if (book.id == 0L) dao.insert(book) else {
            check(dao.update(book) == 1)
            book.id
        }
        done(id)
    }

    fun remove(book: SavedBook, done: () -> Unit) = transact {
        check(dao.delete(book) == 1)
        done()
    }

    private fun transact(operation: suspend () -> Unit) {
        if (saving) return
        saving = true
        error = null
        viewModelScope.launch {
            try { operation() }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { error = "Не удалось сохранить изменения." }
            finally { saving = false }
        }
    }
}

@Composable
fun LibraryScreen(model: LibraryModel = viewModel()) {
    val state by model.data.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf("list") }
    var current by rememberSaveable { mutableLongStateOf(0L) }
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableLongStateOf(0L) }
    var byTitle by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val selected = state.books.firstOrNull { it.book.id == current }
    val back = {
        model.clearError()
        page = if (page == "edit" && current != 0L) "detail" else "list"
    }
    BackHandler(page != "list" && !model.saving, back)

    PracticePage(when (page) { "detail" -> selected?.book?.title ?: "Книга"; "edit" -> "Карточка книги"; else -> "Моя библиотека" },
        back = if (page != "list" && !model.saving) back else null,
        action = { if (page == "list" && state.ready) TextButton(onClick = {
            model.clearError(); current = 0; page = "edit"
        }) { Text("Добавить") } }) { inset ->
        Column(Modifier.padding(inset).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.error?.let { Text(it); Button(onClick = model::reload) { Text("Повторить") } }
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!state.ready) {
                if (state.error == null) CircularProgressIndicator()
                return@Column
            }
            when (page) {
                "edit" -> {
                    if (current != 0L && selected == null) EmptyMessage("Запись не найдена")
                    else BookForm(selected?.book, state.genres, model.saving) { book ->
                        model.save(book) {
                            page = "list"
                            current = it
                        }
                    }
                }
                "detail" -> {
                    if (selected == null) EmptyMessage("Запись не найдена")
                    else Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val book = selected.book
                        Text(book.title, style = MaterialTheme.typography.headlineMedium)
                        Text("${book.author} · ${book.year} · ${book.pages} стр.")
                        Text("Категория: ${selected.genreName}")
                        Text("Создано: ${DateFormat.getDateTimeInstance().format(Date(book.createdAt))}")
                        Text(book.description)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !model.saving, onClick = { page = "edit" }) { Text("Редактировать") }
                            OutlinedButton(enabled = !model.saving, onClick = { confirm = true }) { Text("Удалить") }
                        }
                        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                            title = { Text("Удалить книгу?") }, text = { Text(book.title) },
                            confirmButton = { TextButton(onClick = {
                                confirm = false; model.remove(book) { page = "list"; current = 0 }
                            }) { Text("Удалить") } }, dismissButton = {
                                TextButton(onClick = { confirm = false }) { Text("Отмена") }
                            })
                    }
                }
                else -> {
                    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(),
                        label = { Text("Поиск по названию") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GenreSelect(state.genres, filter, { filter = it }, true)
                        OutlinedButton(onClick = { byTitle = !byTitle }) { Text(if (byTitle) "По названию" else "По дате") }
                    }
                    val matches = state.books.filter {
                        it.book.title.contains(search.trim(), ignoreCase = true) && (filter == 0L || filter == it.book.genreId)
                    }.let { list -> if (byTitle) list.sortedBy { it.book.title.lowercase() } else list }
                    if (matches.isEmpty()) EmptyMessage(if (state.books.isEmpty()) "Добавьте первую книгу" else "Книги не найдены")
                    else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(matches, key = { it.book.id }) { row ->
                            ElevatedCard(onClick = { current = row.book.id; page = "detail"; model.clearError() },
                                modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(row.book.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${row.book.author} · ${row.genreName}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreSelect(genres: List<Genre>, value: Long, select: (Long) -> Unit, all: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(genres.firstOrNull { it.id == value }?.name ?: if (all) "Все жанры" else "Выбрать жанр")
        }
        DropdownMenu(open, { open = false }) {
            if (all) DropdownMenuItem(text = { Text("Все жанры") }, onClick = { select(0); open = false })
            genres.forEach { genre ->
                DropdownMenuItem(text = { Text(genre.name) }, onClick = { select(genre.id); open = false })
            }
        }
    }
}

@Composable
private fun BookForm(book: SavedBook?, genres: List<Genre>, saving: Boolean, save: (SavedBook) -> Unit) {
    var title by rememberSaveable(book?.id) { mutableStateOf(book?.title.orEmpty()) }
    var author by rememberSaveable(book?.id) { mutableStateOf(book?.author.orEmpty()) }
    var description by rememberSaveable(book?.id) { mutableStateOf(book?.description.orEmpty()) }
    var year by rememberSaveable(book?.id) { mutableStateOf(book?.year?.toString().orEmpty()) }
    var pages by rememberSaveable(book?.id) { mutableStateOf(book?.pages?.toString().orEmpty()) }
    var genre by rememberSaveable(book?.id) { mutableLongStateOf(book?.genreId ?: 0L) }
    var invalid by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Название") })
        OutlinedTextField(author, { author = it }, Modifier.fillMaxWidth(), label = { Text("Автор") })
        OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Описание") })
        OutlinedTextField(year, { year = it }, Modifier.fillMaxWidth(), label = { Text("Год издания") }, singleLine = true)
        OutlinedTextField(pages, { pages = it }, Modifier.fillMaxWidth(), label = { Text("Страниц") }, singleLine = true)
        GenreSelect(genres, genre, { genre = it }, false)
        if (invalid) Text("Заполните поля, выберите жанр и укажите корректный год и число страниц.",
            color = MaterialTheme.colorScheme.error)
        Button(enabled = !saving, onClick = {
            val y = year.trim().toIntOrNull()
            val p = pages.trim().toIntOrNull()
            invalid = title.isBlank() || author.isBlank() || description.isBlank() || genre == 0L ||
                y == null || y !in 1..java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) || p == null || p < 1
            if (!invalid && y != null && p != null) {
                save(SavedBook(book?.id ?: 0L, title.trim(), description.trim(),
                    book?.createdAt ?: System.currentTimeMillis(), genre, author.trim(), y, p))
            }
        }) { Text(if (saving) "Сохранение…" else "Сохранить") }
    }
}
