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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import org.koin.java.KoinJavaComponent
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class Info(val next: String?)
data class ResultPage<T>(val info: Info, val results: List<T>)
data class Character(val id: Int, val name: String, val status: String, val species: String,
                     val type: String, val gender: String, val image: String)
data class Location(val id: Int, val name: String, val type: String, val dimension: String,
                    val residents: List<String>)
data class Episode(val id: Int, val name: String, val episode: String,
                   @com.google.gson.annotations.SerializedName("air_date") val date: String,
                   val characters: List<String>)

interface RickApi {
    @GET("character") suspend fun characters(@Query("page") page: Int, @Query("name") name: String?): ResultPage<Character>
    @GET("location") suspend fun locations(@Query("page") page: Int, @Query("name") name: String?): ResultPage<Location>
    @GET("episode") suspend fun episodes(@Query("page") page: Int, @Query("name") name: String?): ResultPage<Episode>
}

data class RickEntry(val id: Int, val title: String, val summary: String, val detail: String, val image: String? = null)
data class RickPage(val items: List<RickEntry>, val hasNext: Boolean)

interface RickMortyRepository {
    suspend fun getCharacters(page: Int, name: String? = null): RickPage
    suspend fun getLocations(page: Int, name: String? = null): RickPage
    suspend fun getEpisodes(page: Int, name: String? = null): RickPage
}

class RickMortyRepositoryImpl(private val api: RickApi) : RickMortyRepository {
    override suspend fun getCharacters(page: Int, name: String?) = api.characters(page, name).let { response ->
        RickPage(response.results.map { RickEntry(it.id, it.name, "${it.status} · ${it.species}",
            "Пол: ${it.gender}\nТип: ${it.type.ifBlank { "не указан" }}", it.image) }, response.info.next != null)
    }
    override suspend fun getLocations(page: Int, name: String?) = api.locations(page, name).let { response ->
        RickPage(response.results.map { RickEntry(it.id, it.name, "${it.type} · ${it.dimension}",
            "Жителей в базе: ${it.residents.size}") }, response.info.next != null)
    }
    override suspend fun getEpisodes(page: Int, name: String?) = api.episodes(page, name).let { response ->
        RickPage(response.results.map { RickEntry(it.id, it.name, "${it.episode} · ${it.date}",
            "Персонажей в эпизоде: ${it.characters.size}") }, response.info.next != null)
    }
}

class PracticeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.PRACTICE != 5) return
        startKoin {
            androidContext(this@PracticeApplication)
            modules(module {
                single {
                    Retrofit.Builder().baseUrl("https://rickandmortyapi.com/api/")
                        .addConverterFactory(GsonConverterFactory.create()).build().create(RickApi::class.java)
                }
                single<RickMortyRepository> { RickMortyRepositoryImpl(get()) }
            })
        }
    }
}

data class RickState(val tab: Int = 0, val page: Int = 1, val query: String = "",
                     val loading: Boolean = true, val data: RickPage? = null, val error: String? = null)

class RickModel : ViewModel() {
    private val repo: RickMortyRepository by KoinJavaComponent.inject(RickMortyRepository::class.java)
    var state by mutableStateOf(RickState())
        private set
    private var job: Job? = null

    init { load() }

    fun load(tab: Int = state.tab, page: Int = state.page, query: String = state.query) {
        job?.cancel()
        state = RickState(tab, page, query)
        job = viewModelScope.launch {
            try {
                val filter = query.takeIf { it.isNotBlank() }
                val data = when (tab) {
                    0 -> repo.getCharacters(page, filter)
                    1 -> repo.getLocations(page, filter)
                    else -> repo.getEpisodes(page, filter)
                }
                state = RickState(tab, page, query, false, data)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: retrofit2.HttpException) {
                state = if (error.code() == 404) RickState(tab, page, query, false, RickPage(emptyList(), false))
                else RickState(tab, page, query, false, error = "Ошибка сервера: HTTP ${error.code()}")
            } catch (_: Exception) {
                state = RickState(tab, page, query, false, error = "Не удалось загрузить данные. Проверьте соединение.")
            }
        }
    }
}

@Composable
fun RickScreen(model: RickModel = viewModel()) {
    val state = model.state
    val tabs = listOf("Персонажи", "Локации", "Эпизоды")
    var input by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    val detail = state.data?.items?.firstOrNull { it.id == selectedId }
    BackHandler(detail != null) { selectedId = null }

    if (detail != null) {
        PracticePage(detail.title, { selectedId = null }) { inset ->
            Column(Modifier.padding(inset).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                detail.image?.let { AsyncImage(it, detail.title, Modifier.size(200.dp), contentScale = ContentScale.Crop) }
                Text(detail.summary, style = MaterialTheme.typography.titleLarge)
                Text(detail.detail)
            }
        }
        return
    }
    PracticePage("Рик и Морти") { inset ->
        Column(Modifier.padding(inset).fillMaxSize()) {
            TabRow(state.tab) {
                tabs.forEachIndexed { i, label ->
                    Tab(selected = state.tab == i, onClick = { selectedId = null; model.load(tab = i, page = 1, query = input.trim()) },
                        text = { Text(label) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), label = { Text("Название") }, singleLine = true)
                Button(onClick = { model.load(page = 1, query = input.trim()) }) { Text("Найти") }
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.error != null -> Column(Modifier.padding(20.dp)) {
                    Text(state.error)
                    Button(onClick = { model.load() }) { Text("Повторить") }
                }
                state.data?.items.isNullOrEmpty() -> EmptyMessage("Ничего не найдено")
                else -> {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.data?.items.orEmpty(), key = { it.id }) { item ->
                            ElevatedCard(onClick = { selectedId = item.id }, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    item.image?.let { AsyncImage(it, item.title, Modifier.size(70.dp), contentScale = ContentScale.Crop) }
                                    Column {
                                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                                        Text(item.summary)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(enabled = state.page > 1, onClick = { model.load(page = state.page - 1) }) { Text("Назад") }
                        Text("Стр. ${state.page}")
                        Button(enabled = state.data?.hasNext == true, onClick = { model.load(page = state.page + 1) }) { Text("Далее") }
                    }
                }
            }
        }
    }
}
