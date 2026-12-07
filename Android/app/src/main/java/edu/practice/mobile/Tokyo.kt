package edu.practice.mobile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Place(val id: Int, val name: String, val category: String, val description: String,
                 val district: String, val rating: Float, @DrawableRes val image: Int)

object PlacesRepository {
    val categories = listOf("Достопримечательности", "Парки и сады", "Гастрономия")
    val places = listOf(
        Place(1, "Сэнсо-дзи", categories[0], "Буддийский храм в Асакусе. Подойдите через ворота Каминаримон и торговую улицу Накамисэ.", "Асакуса", 4.9f, R.drawable.tokyo_01),
        Place(2, "Tokyo Skytree", categories[0], "Смотровая башня в районе Сумида. В ясную погоду обзор простирается далеко за пределы центра.", "Сумида", 4.7f, R.drawable.tokyo_02),
        Place(3, "Мэйдзи-дзингу", categories[0], "Синтоистское святилище, окружённое лесом. Удобно совместить с прогулкой по Харадзюку.", "Сибуя", 4.8f, R.drawable.tokyo_03),
        Place(4, "Синдзюку-гёэн", categories[1], "Большой сад с японским, английским и французским участками. Перед визитом уточните дни работы.", "Синдзюку", 4.8f, R.drawable.tokyo_04),
        Place(5, "Парк Уэно", categories[1], "Парк с музеями, прудом Синобадзу и аллеями. Хорошая отправная точка для прогулки по Тайто.", "Тайто", 4.7f, R.drawable.tokyo_05),
        Place(6, "Сады Хамарикю", categories[1], "Исторический сад у залива с прудами и чайным домиком. В пруды поступает морская вода.", "Тюо", 4.6f, R.drawable.tokyo_06),
        Place(7, "Внешний рынок Цукидзи", categories[2], "Район небольших ресторанов и магазинов. Здесь удобно попробовать суши, омлет тамагояки и закуски.", "Тюо", 4.6f, R.drawable.tokyo_07),
        Place(8, "Tokyo Ramen Street", categories[2], "Галерея ресторанов рамэна на подземном уровне вокзала Токио. Удобная остановка перед поездом.", "Маруноути", 4.5f, R.drawable.tokyo_08),
        Place(9, "Амэёко", categories[2], "Торговые улицы между Уэно и Окатимати. Здесь работают небольшие закусочные и лавки сладостей.", "Тайто", 4.5f, R.drawable.tokyo_09)
    )
}

data class TokyoState(val categories: List<String>, val places: List<Place>, val highlighted: Int? = null)

class TokyoModel : ViewModel() {
    private val mutable = MutableStateFlow(TokyoState(PlacesRepository.categories, PlacesRepository.places))
    val state = mutable.asStateFlow()

    fun select(id: Int) { mutable.value = mutable.value.copy(highlighted = id) }
}

@Composable
fun TokyoScreen(model: TokyoModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val back = { nav.popBackStack(); Unit }
    NavHost(nav, startDestination = "categories") {
        composable("categories") {
            PracticePage("Токио") { inset ->
                LazyVerticalGrid(GridCells.Adaptive(240.dp), Modifier.padding(inset),
                    contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(state.categories) { index, category ->
                        Card(onClick = { nav.navigate("places/$index") }) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(category, style = MaterialTheme.typography.titleLarge)
                                Text("${state.places.count { it.category == category }} места")
                            }
                        }
                    }
                }
            }
        }
        composable("places/{category}", listOf(navArgument("category") { type = NavType.IntType })) { entry ->
            val category = state.categories.getOrNull(entry.arguments?.getInt("category") ?: -1)
            PracticePage(category ?: "Места", back) { inset ->
                LazyVerticalGrid(GridCells.Adaptive(260.dp), Modifier.padding(inset),
                    contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.places.filter { it.category == category }, key = { it.id }) { place ->
                        ElevatedCard(onClick = { model.select(place.id); nav.navigate("details/${place.id}") }) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlaceArt(place, Modifier.fillMaxWidth().height(145.dp))
                                Text(place.name, style = MaterialTheme.typography.titleMedium)
                                Text("${place.district} · ★ ${place.rating}" +
                                    if (state.highlighted == place.id) " · недавно открыто" else "")
                            }
                        }
                    }
                }
            }
        }
        composable("details/{id}", listOf(navArgument("id") { type = NavType.IntType })) { entry ->
            val place = state.places.firstOrNull { it.id == entry.arguments?.getInt("id") }
            PracticePage(place?.name ?: "Место", back) { inset ->
                if (place == null) EmptyMessage("Место не найдено", Modifier.padding(inset))
                else Column(Modifier.padding(inset).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PlaceArt(place, Modifier.widthIn(max = 680.dp).fillMaxWidth().height(210.dp))
                    Text("${place.category} · ★ ${place.rating}")
                    Text(place.description, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun PlaceArt(place: Place, modifier: Modifier) {
    Image(painterResource(place.image), "Фото: ${place.name}", modifier,
        contentScale = ContentScale.Crop)
}
