package com.wasteland.dayzero

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    enum class ItemCategory { ALL, FOOD, MED, GEAR, MAT }

    data class ItemDef(
        val name: String,
        val category: ItemCategory,
        val weight: Double,
        val description: String,
        val usable: Boolean = true
    )

    data class Building(
        val id: String,
        val name: String,
        val tag: String,
        var searchedPercent: Int,
        val dangerMod: Int,
        val lootPool: List<String>
    )

    data class MapLocation(
        val id: String,
        val name: String,
        val type: String,
        val mapX: Float, // 0..1000
        val mapY: Float, // 0..1000
        val radPerHour: Float,
        val radRadius: Float,
        val baseDanger: Int,
        val buildings: MutableList<Building>
    )

    data class Enemy(
        val name: String,
        val type: String, // "mutant", "bandit", "heavy"
        var hp: Int,
        val maxHp: Int,
        val minDmg: Int,
        val maxDmg: Int,
        val loot: List<String>
    )

    data class Recipe(
        val result: String,
        val count: Int,
        val desc: String,
        val ingredients: Map<String, Int>
    )

    // Справочник предметов
    private val itemCatalog = mapOf(
        "Тушенка" to ItemDef("Тушенка", ItemCategory.FOOD, 0.5, "+45 Сытость, +10 HP"),
        "Консервы" to ItemDef("Консервы", ItemCategory.FOOD, 0.4, "+30 Сытость, +5 Жажда"),
        "Сухари" to ItemDef("Сухари", ItemCategory.FOOD, 0.2, "+20 Сытость, -5 Жажда"),
        "Чистая вода" to ItemDef("Чистая вода", ItemCategory.FOOD, 0.5, "+40 Жажда, -5 Рад"),
        "Грязная вода" to ItemDef("Грязная вода", ItemCategory.FOOD, 0.5, "+25 Жажда, +8 Рад"),
        "Аптечка АИ-2" to ItemDef("Аптечка АИ-2", ItemCategory.MED, 0.3, "+50 HP, -15 Рад"),
        "Бинт" to ItemDef("Бинт", ItemCategory.MED, 0.1, "+22 HP"),
        "Антирадин" to ItemDef("Антирадин", ItemCategory.MED, 0.1, "-45 Радиация, -10 Жажда"),
        "Угольный фильтр" to ItemDef("Угольный фильтр", ItemCategory.MED, 0.2, "-18 Радиация"),
        "Нож" to ItemDef("Нож", ItemCategory.GEAR, 0.4, "Оружие (урон 12–18)"),
        "Самодельное копье" to ItemDef("Самодельное копье", ItemCategory.GEAR, 1.2, "Оружие (урон 16–24)"),
        "Обрез" to ItemDef("Обрез", ItemCategory.GEAR, 2.3, "Оружие (урон 32–48, нужен патрон)"),
        "Автомат АК-74" to ItemDef("Автомат АК-74", ItemCategory.GEAR, 3.6, "Оружие (урон 45–65, нужен патрон)"),
        "Противогаз ГП-5" to ItemDef("Противогаз ГП-5", ItemCategory.GEAR, 0.9, "Защита от радиации +65%"),
        "Бронежилет" to ItemDef("Бронежилет", ItemCategory.GEAR, 4.5, "Снижает урон в бою на 35%"),
        "Фонарик" to ItemDef("Фонарик", ItemCategory.GEAR, 0.3, "+15% прогресса обыска зданий"),
        "Патроны" to ItemDef("Патроны", ItemCategory.MAT, 0.05, "Боеприпасы для огнестрела", false),
        "Металлолом" to ItemDef("Металлолом", ItemCategory.MAT, 0.8, "Материал для крафта", false),
        "Тряпки" to ItemDef("Тряпки", ItemCategory.MAT, 0.1, "Материал для бинтов и фильтров", false),
        "Дрова" to ItemDef("Дрова", ItemCategory.MAT, 1.0, "Топливо для костра и кипячения", false),
        "Изолента" to ItemDef("Изолента", ItemCategory.MAT, 0.1, "Синяя изолента — основа всего", false)
    )

    private val recipes = listOf(
        Recipe("Чистая вода", 1, "+40 Жажда, -5 Рад", mapOf("Грязная вода" to 1, "Дрова" to 1)),
        Recipe("Бинт", 1, "+22 HP", mapOf("Тряпки" to 2)),
        Recipe("Угольный фильтр", 1, "-18 Рад", mapOf("Тряпки" to 2, "Дрова" to 1)),
        Recipe("Самодельное копье", 1, "Оружие (16–24 урон)", mapOf("Металлолом" to 2, "Дрова" to 1, "Изолента" to 1)),
        Recipe("Антирадин", 1, "-45 Рад", mapOf("Угольный фильтр" to 1, "Чистая вода" to 1))
    )

    // Игровое состояние
    private var day = 1
    private var hour = 9
    private var hp = 100
    private var satiety = 82
    private var water = 78
    private var radiation = 4
    private var energy = 95

    private var equippedWeapon = "Кулаки"
    private var equippedArmor = "Нет"
    private var equippedMask = "Нет"
    private var hasFlashlight = false

    private val inventory = mutableMapOf<String, Int>()
    private lateinit var locations: List<MapLocation>
    private var currentLocIndex = 0
    private var selectedLocIndex = 0

    // Навигация: 0=Карта, 1=Лагерь, 2=Рюкзак, 3=Крафт, 4=Выживший
    private var activeTab = 0
    private var bagFilter = ItemCategory.ALL

    // Бой
    private var currentEnemy: Enemy? = null
    private var actionPoints = 4
    private val maxActionPoints = 4

    private val logMessages = mutableListOf<String>()
    private val maxCarryWeight = 28.0

    // UI ссылки
    private lateinit var rootLayout: LinearLayout
    private lateinit var topHudContainer: LinearLayout
    private lateinit var mainContentFrame: FrameLayout
    private lateinit var bottomNavContainer: LinearLayout
    private var mapViewRef: WastelandMapView? = null

    // Палитра Day R Survival
    private val cBgDark = Color.parseColor("#111411")
    private val cPanel = Color.parseColor("#1A1F1A")
    private val cPanelAlt = Color.parseColor("#222822")
    private val cBorder = Color.parseColor("#384237")
    private val cOlive = Color.parseColor("#4D632B")
    private val cOliveBright = Color.parseColor("#6B8A3B")
    private val cAmber = Color.parseColor("#C88A2E")
    private val cRust = Color.parseColor("#9C3D26")
    private val cRad = Color.parseColor("#7AB82E")
    private val cText = Color.parseColor("#E3E7DF")
    private val cMuted = Color.parseColor("#8F998B")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initDefaultWorld()
        loadGame()

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cBgDark)
        }

        topHudContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cPanel)
        }

        mainContentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        bottomNavContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(cPanel)
        }

        rootLayout.addView(topHudContainer)
        rootLayout.addView(mainContentFrame)
        rootLayout.addView(bottomNavContainer)
        setContentView(rootLayout)

        renderAll()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun initDefaultWorld() {
        locations = listOf(
            MapLocation(
                "checkpoint", "Блокпост «Рассвет»", "Безопасный лагерь",
                180f, 760f, 0.2f, 35f, 5,
                mutableListOf(
                    Building("b1", "Полевая кухня", "Еда / Вода", 0, -5, listOf("Грязная вода", "Сухари", "Дрова")),
                    Building("b2", "Склад снабжения", "Ресурсы", 0, 0, listOf("Тряпки", "Дрова", "Изолента", "Нож"))
                )
            ),
            MapLocation(
                "village", "Деревня Сосновка", "Заброшенное село",
                340f, 580f, 1.4f, 65f, 22,
                mutableListOf(
                    Building("v1", "Бревенчатые избы", "Быт / Еда", 0, 0, listOf("Консервы", "Сухари", "Тряпки", "Дрова", "Изолента")),
                    Building("v2", "Сельский медпункт", "Медицина", 0, 5, listOf("Бинт", "Угольный фильтр", "Тряпки")),
                    Building("v3", "Колхозный сарай", "Инструменты", 0, 10, listOf("Металлолом", "Дрова", "Фонарик", "Изолента"))
                )
            ),
            MapLocation(
                "highway", "Трасса М-4 (Затор)", "Брошенная колонна",
                520f, 690f, 2.6f, 80f, 32,
                mutableListOf(
                    Building("h1", "Армейский грузовик", "Снаряжение", 0, 10, listOf("Тушенка", "Патроны", "Бронежилет", "Металлолом")),
                    Building("h2", "Гражданские фуры", "Припасы", 0, 0, listOf("Консервы", "Грязная вода", "Изолента", "Металлолом"))
                )
            ),
            MapLocation(
                "city", "Город Приозерск", "Руины мегаполиса",
                560f, 410f, 4.8f, 125f, 45,
                mutableListOf(
                    Building("c1", "Городская Аптека", "Медицина", 0, 5, listOf("Аптечка АИ-2", "Антирадин", "Бинт", "Угольный фильтр")),
                    Building("c2", "Универмаг «Заря»", "Еда / Вещи", 0, 10, listOf("Тушенка", "Консервы", "Чистая вода", "Фонарик", "Изолента")),
                    Building("c3", "Гаражный кооператив", "Металл / Оружие", 0, 15, listOf("Металлолом", "Обрез", "Патроны", "Изолента")),
                    Building("c4", "Охотничий магазин", "Оружие", 0, 20, listOf("Обрез", "Патроны", "Нож", "Бронежилет"))
                )
            ),
            MapLocation(
                "station", "Станция «Тупик»", "Ж/Д узел",
                290f, 310f, 3.8f, 95f, 38,
                mutableListOf(
                    Building("s1", "Почтовый вагон", "Посылки", 0, 5, listOf("Консервы", "Тряпки", "Фонарик", "Изолента")),
                    Building("s2", "Локомотивное депо", "Металл", 0, 12, listOf("Металлолом", "Дрова", "Противогаз ГП-5"))
                )
            ),
            MapLocation(
                "chemplant", "Химзавод «Азот»", "Зона заражения",
                790f, 520f, 8.5f, 145f, 55,
                mutableListOf(
                    Building("p1", "Склад химзащиты", "Защита", 0, 10, listOf("Противогаз ГП-5", "Угольный фильтр", "Антирадин")),
                    Building("p2", "Лаборатория №4", "Редкие мед.", 0, 15, listOf("Антирадин", "Аптечка АИ-2", "Чистая вода"))
                )
            ),
            MapLocation(
                "bunker", "Бункер «Объект-14»", "Военный комплекс",
                810f, 210f, 12.5f, 160f, 68,
                mutableListOf(
                    Building("k1", "Оружейная комната", "Топ оружие", 0, 15, listOf("Автомат АК-74", "Патроны", "Бронежилет")),
                    Building("k2", "Офицерский склад", "Армейский лут", 0, 10, listOf("Тушенка", "Аптечка АИ-2", "Антирадин", "Чистая вода"))
                )
            )
        )

        inventory.clear()
        inventory["Консервы"] = 2
        inventory["Грязная вода"] = 2
        inventory["Бинт"] = 1
        inventory["Дрова"] = 2
        inventory["Нож"] = 1
        equippedWeapon = "Нож"
        logMessages.clear()
        addLog("День 1. Вы вышли на связь у Блокпоста «Рассвет». Выберите цель на карте.")
    }

    private fun currentWeight(): Double {
        var total = 0.0
        for ((name, count) in inventory) {
            val w = itemCatalog[name]?.weight ?: 0.2
            total += w * count
        }
        return (total * 10).roundToInt() / 10.0
    }

    private fun addLog(msg: String) {
        val stamp = String.format("[%02d:00] ", hour)
        logMessages.add(0, stamp + msg)
        if (logMessages.size > 15) logMessages.removeAt(logMessages.lastIndex)
    }

    private fun advanceTime(hours: Int) {
        val loc = locations[currentLocIndex]
        repeat(hours) {
            hour++
            if (hour >= 24) {
                hour = 0
                day++
            }
            satiety = max(0, satiety - 3)
            water = max(0, water - 4)

            val maskMult = if (equippedMask == "Противогаз ГП-5") 0.35f else 1.0f
            val radGain = (loc.radPerHour * maskMult).roundToInt()
            radiation = min(100, radiation + radGain)

            if (satiety == 0) hp = max(0, hp - 4)
            if (water == 0) hp = max(0, hp - 6)
            if (radiation >= 40) hp = max(0, hp - (radiation / 20))
        }
    }

    private fun distanceKm(a: MapLocation, b: MapLocation): Int {
        val px = hypot((a.mapX - b.mapX).toDouble(), (a.mapY - b.mapY).toDouble())
        return max(1, (px * 0.12).roundToInt())
    }

    private fun travelToSelected() {
        if (selectedLocIndex == currentLocIndex) return
        val from = locations[currentLocIndex]
        val to = locations[selectedLocIndex]
        val km = distanceKm(from, to)
        val hoursNeeded = max(1, (km / 8.0).roundToInt())
        val energyCost = min(65, max(8, km / 2))

        if (currentWeight() > maxCarryWeight) {
            addLog("Перегруз! Выбросьте лишнее из рюкзака.")
            renderAll()
            return
        }
        if (energy < energyCost) {
            addLog("Недостаточно сил для перехода ($energyCost энг.). Разбейте лагерь.")
            renderAll()
            return
        }

        energy -= energyCost
        currentLocIndex = selectedLocIndex
        advanceTime(hoursNeeded)
        addLog("Переход в «${to.name}» ($km км, ${hoursNeeded}ч).")

        if (hp > 0 && Random.nextInt(100) < (to.baseDanger / 2)) {
            triggerAmbush(to)
        }
        saveGame()
        renderAll()
    }

    private fun searchBuilding(building: Building) {
        if (building.searchedPercent >= 100) {
            addLog("«${building.name}» уже полностью обыскано.")
            renderAll()
            return
        }
        if (energy < 10) {
            addLog("Нет сил на обыск. Отдохните у костра.")
            renderAll()
            return
        }

        energy -= 10
        advanceTime(1)
        if (hp <= 0) {
            saveGame()
            renderAll()
            return
        }

        val loc = locations[currentLocIndex]
        val bonus = if (hasFlashlight) 15 else 0
        val progressGain = Random.nextInt(25, 45) + bonus
        building.searchedPercent = min(100, building.searchedPercent + progressGain)

        val danger = max(5, loc.baseDanger + building.dangerMod)
        if (Random.nextInt(100) < danger) {
            triggerAmbush(loc)
            saveGame()
            renderAll()
            return
        }

        if (Random.nextInt(100) < 82) {
            val found = building.lootPool.random()
            val qty = if (found == "Патроны") Random.nextInt(3, 8) else 1
            inventory[found] = (inventory[found] ?: 0) + qty
            addLog("${building.name} (${building.searchedPercent}%): найдено «$found» ×$qty.")
        } else {
            addLog("${building.name} (${building.searchedPercent}%): среди хлама ничего ценного.")
        }
        saveGame()
        renderAll()
    }

    private fun triggerAmbush(loc: MapLocation) {
        currentEnemy = when {
            loc.radPerHour >= 8f -> Enemy("Боец в экзоброне", "heavy", 85, 85, 16, 25, listOf("Аптечка АИ-2", "Патроны", "Тушенка"))
            loc.radPerHour >= 3.5f -> Enemy("Вооруженный мародер", "bandit", 52, 52, 10, 17, listOf("Консервы", "Патроны", "Бинт"))
            else -> Enemy("Мутировавший волк", "mutant", 34, 34, 7, 13, listOf("Тряпки", "Консервы"))
        }
        actionPoints = maxActionPoints
        addLog("ЗАСАДА! Напал: ${currentEnemy!!.name}!")
    }

    private fun combatAction(type: Int) {
        val enemy = currentEnemy ?: return
        when (type) {
            1 -> { // Быстрая атака (2 ОД)
                if (actionPoints < 2) return
                actionPoints -= 2
                val dmg = calcPlayerDamage(aimed = false)
                enemy.hp = max(0, enemy.hp - dmg)
                addLog("Быстрая атака ($equippedWeapon): -$dmg HP врагу.")
            }
            2 -> { // Прицельный выстрел / удар (3 ОД)
                if (actionPoints < 3) return
                actionPoints -= 3
                val dmg = calcPlayerDamage(aimed = true)
                enemy.hp = max(0, enemy.hp - dmg)
                addLog("Прицельный удар ($equippedWeapon): КРИТ -$dmg HP!")
            }
            3 -> { // Перевязка в бою (2 ОД)
                if (actionPoints < 2) return
                if ((inventory["Бинт"] ?: 0) > 0) {
                    removeItem("Бинт", 1)
                    actionPoints -= 2
                    hp = min(100, hp + 22)
                    addLog("Перевязка в бою: +22 HP.")
                } else if ((inventory["Аптечка АИ-2"] ?: 0) > 0) {
                    removeItem("Аптечка АИ-2", 1)
                    actionPoints -= 2
                    hp = min(100, hp + 50)
                    addLog("Применена АИ-2: +50 HP.")
                }
            }
            4 -> { // Отступление (3 ОД)
                if (actionPoints < 3) return
                actionPoints -= 3
                if (Random.nextInt(100) < 70) {
                    addLog("Вы разорвали дистанцию и ушли от погони!")
                    currentEnemy = null
                    saveGame()
                    renderAll()
                    return
                } else {
                    addLog("Путь отрезан! Отступить не удалось.")
                }
            }
        }

        if (enemy.hp <= 0) {
            val drop = enemy.loot.random()
            val qty = if (drop == "Патроны") Random.nextInt(3, 7) else 1
            inventory[drop] = (inventory[drop] ?: 0) + qty
            addLog("Победа над «${enemy.name}»! Трофей: $drop ×$qty.")
            currentEnemy = null
            saveGame()
            renderAll()
            return
        }

        if (actionPoints < 2) {
            endPlayerTurn()
        } else {
            renderAll()
        }
    }

    private fun endPlayerTurn() {
        val enemy = currentEnemy ?: return
        var rawDmg = Random.nextInt(enemy.minDmg, enemy.maxDmg + 1)
        if (equippedArmor == "Бронежилет") {
            rawDmg = (rawDmg * 0.65).roundToInt()
        }
        hp = max(0, hp - rawDmg)
        addLog("${enemy.name} атакует: -$rawDmg HP.")
        if (hp <= 0) {
            currentEnemy = null
            addLog("Вы погибли в бою...")
        } else {
            actionPoints = maxActionPoints
        }
        saveGame()
        renderAll()
    }

    private fun calcPlayerDamage(aimed: Boolean): Int {
        val mult = if (aimed) 1.45 else 1.0
        val base = when (equippedWeapon) {
            "Автомат АК-74" -> if (removeItem("Патроны", 1)) Random.nextInt(45, 66) else Random.nextInt(12, 18)
            "Обрез" -> if (removeItem("Патроны", 1)) Random.nextInt(32, 49) else Random.nextInt(10, 16)
            "Самодельное копье" -> Random.nextInt(16, 25)
            "Нож" -> Random.nextInt(12, 19)
            else -> Random.nextInt(6, 11)
        }
        return (base * mult).roundToInt()
    }

    private fun restAtCamp(withFire: Boolean) {
        if (withFire && !removeItem("Дрова", 1)) {
            addLog("Для костра нужны Дрова.")
            renderAll()
            return
        }
        advanceTime(4)
        if (hp > 0) {
            if (withFire) {
                energy = min(100, energy + 60)
                hp = min(100, hp + 14)
                addLog("Отдых у теплого костра (4ч): +60 Энергия, +14 HP.")
            } else {
                energy = min(100, energy + 32)
                addLog("Сон в спальнике без костра (4ч): +32 Энергия.")
            }
        }
        saveGame()
        renderAll()
    }

    private fun useItem(name: String) {
        when (name) {
            "Тушенка" -> if (removeItem(name, 1)) {
                satiety = min(100, satiety + 45)
                hp = min(100, hp + 10)
                addLog("Съедена тушенка (+45 Сытость, +10 HP).")
            }
            "Консервы" -> if (removeItem(name, 1)) {
                satiety = min(100, satiety + 30)
                water = min(100, water + 5)
                addLog("Съедены консервы (+30 Сытость).")
            }
            "Сухари" -> if (removeItem(name, 1)) {
                satiety = min(100, satiety + 20)
                water = max(0, water - 5)
                addLog("Съедены сухари (+20 Сытость, -5 Жажда).")
            }
            "Чистая вода" -> if (removeItem(name, 1)) {
                water = min(100, water + 40)
                radiation = max(0, radiation - 5)
                addLog("Выпита чистая вода (+40 Жажда, -5 Рад).")
            }
            "Грязная вода" -> if (removeItem(name, 1)) {
                water = min(100, water + 25)
                radiation = min(100, radiation + 8)
                addLog("Выпита грязная вода (+25 Жажда, +8 Рад).")
            }
            "Аптечка АИ-2" -> if (removeItem(name, 1)) {
                hp = min(100, hp + 50)
                radiation = max(0, radiation - 15)
                addLog("Применена аптечка АИ-2 (+50 HP, -15 Рад).")
            }
            "Бинт" -> if (removeItem(name, 1)) {
                hp = min(100, hp + 22)
                addLog("Раны перевязаны (+22 HP).")
            }
            "Антирадин" -> if (removeItem(name, 1)) {
                radiation = max(0, radiation - 45)
                water = max(0, water - 10)
                addLog("Принят антирадин (-45 Рад).")
            }
            "Угольный фильтр" -> if (removeItem(name, 1)) {
                radiation = max(0, radiation - 18)
                addLog("Использован угольный фильтр (-18 Рад).")
            }
            "Нож", "Самодельное копье", "Обрез", "Автомат АК-74" -> {
                equippedWeapon = name
                addLog("В руках: $name.")
            }
            "Бронежилет" -> {
                equippedArmor = name
                addLog("Надет: Бронежилет.")
            }
            "Противогаз ГП-5" -> {
                equippedMask = name
                addLog("Надет: Противогаз ГП-5.")
            }
            "Фонарик" -> {
                hasFlashlight = true
                addLog("Фонарик закреплен на разгрузке (+15% к обыску).")
            }
        }
        saveGame()
        renderAll()
    }

    private fun craft(recipe: Recipe) {
        for ((item, need) in recipe.ingredients) {
            if ((inventory[item] ?: 0) < need) {
                addLog("Не хватает ресурсов для «${recipe.result}».")
                renderAll()
                return
            }
        }
        for ((item, need) in recipe.ingredients) {
            removeItem(item, need)
        }
        inventory[recipe.result] = (inventory[recipe.result] ?: 0) + recipe.count
        addLog("Создано: ${recipe.result} ×${recipe.count}.")
        saveGame()
        renderAll()
    }

    private fun removeItem(name: String, count: Int): Boolean {
        val have = inventory[name] ?: 0
        if (have < count) return false
        if (have == count) inventory.remove(name) else inventory[name] = have - count
        return true
    }

    // Сохранение и загрузка через SharedPreferences
    private fun saveGame() {
        val prefs = getSharedPreferences("dayzero_save", Context.MODE_PRIVATE)
        val root = JSONObject().apply {
            put("day", day)
            put("hour", hour)
            put("hp", hp)
            put("satiety", satiety)
            put("water", water)
            put("radiation", radiation)
            put("energy", energy)
            put("currentLoc", currentLocIndex)
            put("selectedLoc", selectedLocIndex)
            put("weapon", equippedWeapon)
            put("armor", equippedArmor)
            put("mask", equippedMask)
            put("flashlight", hasFlashlight)

            val invObj = JSONObject()
            inventory.forEach { (k, v) -> invObj.put(k, v) }
            put("inventory", invObj)

            val bArr = JSONArray()
            locations.forEach { loc ->
                loc.buildings.forEach { b ->
                    bArr.put(JSONObject().apply {
                        put("id", b.id)
                        put("pct", b.searchedPercent)
                    })
                }
            }
            put("buildings", bArr)
        }
        prefs.edit().putString("state", root.toString()).apply()
    }

    private fun loadGame() {
        val prefs = getSharedPreferences("dayzero_save", Context.MODE_PRIVATE)
        val raw = prefs.getString("state", null) ?: return
        try {
            val root = JSONObject(raw)
            day = root.optInt("day", 1)
            hour = root.optInt("hour", 9)
            hp = root.optInt("hp", 100)
            satiety = root.optInt("satiety", 82)
            water = root.optInt("water", 78)
            radiation = root.optInt("radiation", 4)
            energy = root.optInt("energy", 95)
            currentLocIndex = root.optInt("currentLoc", 0).coerceIn(0, locations.lastIndex)
            selectedLocIndex = root.optInt("selectedLoc", 0).coerceIn(0, locations.lastIndex)
            equippedWeapon = root.optString("weapon", "Нож")
            equippedArmor = root.optString("armor", "Нет")
            equippedMask = root.optString("mask", "Нет")
            hasFlashlight = root.optBoolean("flashlight", false)

            val invObj = root.optJSONObject("inventory")
            if (invObj != null) {
                inventory.clear()
                val keys = invObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    inventory[k] = invObj.getInt(k)
                }
            }
            val bArr = root.optJSONArray("buildings")
            if (bArr != null) {
                val mapPct = mutableMapOf<String, Int>()
                for (i in 0 until bArr.length()) {
                    val o = bArr.getJSONObject(i)
                    mapPct[o.getString("id")] = o.getInt("pct")
                }
                locations.forEach { loc ->
                    loc.buildings.forEach { b ->
                        b.searchedPercent = mapPct[b.id] ?: b.searchedPercent
                    }
                }
            }
            addLog("Загружено сохранение (День $day).")
        } catch (_: Exception) {
        }
    }

    // ==================== ОТРИСОВКА ИНТЕРФЕЙСА ====================

    private fun renderAll() {
        renderTopHud()
        mainContentFrame.removeAllViews()

        if (hp <= 0) {
            renderDeathScreen()
            bottomNavContainer.visibility = View.GONE
            return
        }

        if (currentEnemy != null) {
            renderCombatScreen(currentEnemy!!)
            bottomNavContainer.visibility = View.GONE
            return
        }

        bottomNavContainer.visibility = View.VISIBLE
        renderBottomNav()

        when (activeTab) {
            0 -> renderMapScreen()
            1 -> renderCampScreen()
            2 -> renderBackpackScreen()
            3 -> renderCraftScreen()
            4 -> renderSurvivorScreen()
        }
    }

    private fun renderTopHud() {
        topHudContainer.removeAllViews()
        topHudContainer.setPadding(dp(12), dp(8), dp(12), dp(8))

        val loc = locations[currentLocIndex]
        val temp = if (hour in 6..19) "+14°C" else "+3°C"

        // Верхняя строка: День, Время, Погода, Фон радиации
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(this).apply {
            text = String.format("ДЕНЬ %d  •  %02d:00  •  %s", day, hour, temp)
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val radZoneTv = TextView(this).apply {
            text = "☢ ${loc.radPerHour} Р/ч"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (loc.radPerHour >= 5f) Color.parseColor("#E05A47") else cRad)
        }
        topRow.addView(titleTv)
        topRow.addView(radZoneTv)
        topHudContainer.addView(topRow)

        // Вторая строка: 5 компактных капсул показателей
        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        statsRow.addView(statBadge("HP", hp, Color.parseColor("#C94032")))
        statsRow.addView(statBadge("ЕДА", satiety, Color.parseColor("#B58932")))
        statsRow.addView(statBadge("ВОДА", water, Color.parseColor("#3282A8")))
        statsRow.addView(statBadge("РАД", radiation, cRad))
        statsRow.addView(statBadge("СИЛЫ", energy, Color.parseColor("#6E828A")))
        topHudContainer.addView(statsRow)

        // Разделитель
        topHudContainer.addView(View(this).apply {
            setBackgroundColor(cBorder)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(6)
            }
        })
    }

    private fun statBadge(label: String, value: Int, color: Int): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = boxDrawable(cPanelAlt, cBorder, 6f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }
        val valTv = TextView(this).apply {
            text = "$value%"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(color)
        }
        val lblTv = TextView(this).apply {
            text = label
            textSize = 9f
            setTextColor(cMuted)
        }
        box.addView(valTv)
        box.addView(lblTv)
        return box
    }

    private fun renderBottomNav() {
        bottomNavContainer.removeAllViews()
        bottomNavContainer.setPadding(dp(4), dp(6), dp(4), dp(8))

        val items = listOf(
            "КАРТА",
            "ЛАГЕРЬ",
            "РЮКЗАК",
            "КРАФТ",
            "ПЕРС"
        )
        items.forEachIndexed { idx, title ->
            val selected = activeTab == idx
            val btn = TextView(this).apply {
                text = title
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) cText else cMuted)
                background = boxDrawable(if (selected) cOlive else cPanel, if (selected) cOliveBright else cBorder, 8f)
                setPadding(0, dp(10), 0, dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener {
                    activeTab = idx
                    renderAll()
                }
            }
            bottomNavContainer.addView(btn)
        }
    }

    // ==================== ВКЛАДКА 0: КАРТА И ЛОКАЦИЯ ====================

    private fun renderMapScreen() {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Верхняя половина: Интерактивная 2D-карта
        val mapFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.05f
            )
        }

        val mapView = WastelandMapView(this).apply {
            onSelectLocation = { idx ->
                selectedLocIndex = idx
                renderAll()
            }
        }
        mapViewRef = mapView
        mapFrame.addView(mapView)

        // Плавающая плашка последнего события поверх карты
        if (logMessages.isNotEmpty()) {
            val ticker = TextView(this).apply {
                text = logMessages.first()
                textSize = 11f
                setTextColor(cText)
                background = boxDrawable(Color.parseColor("#CC141814"), cBorder, 6f)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.TOP
                    setMargins(dp(8), dp(8), dp(8), 0)
                }
            }
            mapFrame.addView(ticker)
        }
        wrapper.addView(mapFrame)

        // Нижняя половина: Карточка выбранной локации и здания для обыска
        val bottomScroll = ScrollView(this).apply {
            setBackgroundColor(cPanel)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.95f
            )
        }
        val locPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(14))
        }

        val targetLoc = locations[selectedLocIndex]
        val isHere = selectedLocIndex == currentLocIndex

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val locTitle = TextView(this).apply {
            text = "${targetLoc.name} (${targetLoc.type})"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val radBadge = TextView(this).apply {
            text = "☢ ${targetLoc.radPerHour} Р/ч"
            textSize = 12f
            setTextColor(cAmber)
        }
        headerRow.addView(locTitle)
        headerRow.addView(radBadge)
        locPanel.addView(headerRow)

        if (!isHere) {
            val km = distanceKm(locations[currentLocIndex], targetLoc)
            val hrs = max(1, (km / 8.0).roundToInt())
            val en = min(65, max(8, km / 2))
            val info = TextView(this).apply {
                text = "Дистанция: $km км  •  Время в пути: ${hrs}ч  •  Расход сил: -$en"
                textSize = 12f
                setTextColor(cMuted)
                setPadding(0, dp(4), 0, dp(10))
            }
            locPanel.addView(info)
            locPanel.addView(actionButton("ОТПРАВИТЬСЯ В «${targetLoc.name.uppercase()}»", cAmber) {
                travelToSelected()
            })
        } else {
            val subHint = TextView(this).apply {
                text = "Объекты для обыска (нажмите, чтобы искать припасы):"
                textSize = 11f
                setTextColor(cMuted)
                setPadding(0, dp(4), 0, dp(8))
            }
            locPanel.addView(subHint)

            targetLoc.buildings.forEach { b ->
                val bCard = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = boxDrawable(cPanelAlt, cBorder, 8f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                }

                val leftCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val bName = TextView(this).apply {
                    text = "${b.name}  [${b.searchedPercent}%]"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (b.searchedPercent >= 100) cMuted else cText)
                }
                val bTag = TextView(this).apply {
                    text = "Профиль: ${b.tag}"
                    textSize = 11f
                    setTextColor(cMuted)
                }
                leftCol.addView(bName)
                leftCol.addView(bTag)

                val searchBtn = TextView(this).apply {
                    text = if (b.searchedPercent >= 100) "ПУСТО" else "ОБЫСК (1ч)"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(cText)
                    background = boxDrawable(
                        if (b.searchedPercent >= 100) cBgDark else cOlive,
                        cBorder,
                        6f
                    )
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    setOnClickListener { searchBuilding(b) }
                }

                bCard.addView(leftCol)
                bCard.addView(searchBtn)
                locPanel.addView(bCard)
            }
        }

        bottomScroll.addView(locPanel)
        wrapper.addView(bottomScroll)
        mainContentFrame.addView(wrapper)
    }

    // ==================== ВКЛАДКА 1: ЛАГЕРЬ И КОСТЕР ====================

    private fun renderCampScreen() {
        val scroll = ScrollView(this).apply { setPadding(dp(12), dp(12), dp(12), dp(16)) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val campCard = cardContainer()
        campCard.addView(sectionTitle("ПРИВАЛ В ЛОКАЦИИ «${locations[currentLocIndex].name.uppercase()}»"))
        val woodCount = inventory["Дрова"] ?: 0
        val dirtyWater = inventory["Грязная вода"] ?: 0

        val statusTv = TextView(this).apply {
            text = "Дрова в рюкзаке: $woodCount шт.  |  Грязная вода: $dirtyWater шт.\nКостер восстанавливает больше сил, лечит раны и позволяет кипятить воду."
            textSize = 12f
            setTextColor(cMuted)
            setPadding(0, dp(4), 0, dp(10))
        }
        campCard.addView(statusTv)

        campCard.addView(actionButton("РАЗВЕСТИ КОСТЕР И ОТДОХНУТЬ (4ч, -1 Дрова)", cOlive) {
            restAtCamp(withFire = true)
        })
        campCard.addView(actionButton("ХОЛОДНЫЙ СОН БЕЗ КОСТРА (4ч, +32 Силы)", cPanelAlt) {
            restAtCamp(withFire = false)
        })

        if (dirtyWater > 0 && woodCount > 0) {
            campCard.addView(actionButton("ПРОКИПЯТИТЬ ВОДУ (1 Грязная вода + 1 Дрова)", cAmber) {
                craft(recipes.first())
            })
        }
        col.addView(campCard)

        // Журнал событий
        val logCard = cardContainer()
        logCard.addView(sectionTitle("БОРТОВОЙ ЖУРНАЛ ВЫЖИВАНИЯ"))
        logMessages.take(8).forEachIndexed { i, line ->
            logCard.addView(TextView(this).apply {
                text = line
                textSize = 12f
                setTextColor(if (i == 0) cText else cMuted)
                setPadding(0, dp(3), 0, dp(3))
            })
        }
        col.addView(logCard)

        scroll.addView(col)
        mainContentFrame.addView(scroll)
    }

    // ==================== ВКЛАДКА 2: РЮКЗАК ====================

    private fun renderBackpackScreen() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val w = currentWeight()
        val weightHeader = TextView(this).apply {
            text = "ВЕС РЮКЗАКА: $w / $maxCarryWeight кг"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (w > maxCarryWeight) Color.parseColor("#E05A47") else cText)
            setPadding(0, 0, 0, dp(8))
        }
        col.addView(weightHeader)

        // Фильтры категорий
        val filterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(8))
        }
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val filters = listOf(
            ItemCategory.ALL to "ВСЕ",
            ItemCategory.FOOD to "ЕДА/ВОДА",
            ItemCategory.MED to "МЕДИЦИНА",
            ItemCategory.GEAR to "СНАРЯГА",
            ItemCategory.MAT to "РЕСУРСЫ"
        )
        filters.forEach { (cat, label) ->
            val active = bagFilter == cat
            filterRow.addView(TextView(this).apply {
                text = label
                textSize = 11f
                setTextColor(if (active) cText else cMuted)
                background = boxDrawable(if (active) cOlive else cPanel, cBorder, 6f)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(6) }
                setOnClickListener {
                    bagFilter = cat
                    renderAll()
                }
            })
        }
        filterScroll.addView(filterRow)
        col.addView(filterScroll)

        val listScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val filtered = inventory.entries.filter { (name, _) ->
            val def = itemCatalog[name]
            bagFilter == ItemCategory.ALL || def?.category == bagFilter
        }

        if (filtered.isEmpty()) {
            listCol.addView(TextView(this).apply {
                text = "В этой категории пусто."
                setTextColor(cMuted)
                setPadding(0, dp(16), 0, 0)
            })
        } else {
            filtered.forEach { (name, qty) ->
                val def = itemCatalog[name]
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = boxDrawable(cPanel, cBorder, 8f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                }

                val infoCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val itemWeight = ((def?.weight ?: 0.2) * qty * 10).roundToInt() / 10.0
                infoCol.addView(TextView(this).apply {
                    text = "$name ×$qty  (${itemWeight} кг)"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(cText)
                })
                infoCol.addView(TextView(this).apply {
                    text = def?.description ?: ""
                    textSize = 11f
                    setTextColor(cMuted)
                })
                row.addView(infoCol)

                if (def?.usable == true) {
                    val btnLabel = if (def.category == ItemCategory.GEAR) "НАДЕТЬ" else "ПРИМЕН."
                    row.addView(TextView(this).apply {
                        text = btnLabel
                        textSize = 10f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(cText)
                        background = boxDrawable(cOlive, cBorder, 6f)
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { rightMargin = dp(4) }
                        setOnClickListener { useItem(name) }
                    })
                }

                // Кнопка выбросить 1 шт.
                row.addView(TextView(this).apply {
                    text = "✕"
                    textSize = 12f
                    setTextColor(cMuted)
                    background = boxDrawable(cPanelAlt, cBorder, 6f)
                    setPadding(dp(9), dp(7), dp(9), dp(7))
                    setOnClickListener {
                        removeItem(name, 1)
                        addLog("Выброшено: $name ×1.")
                        saveGame()
                        renderAll()
                    }
                })

                listCol.addView(row)
            }
        }

        listScroll.addView(listCol)
        col.addView(listScroll)
        mainContentFrame.addView(col)
    }

    // ==================== ВКЛАДКА 3: КРАФТ ====================

    private fun renderCraftScreen() {
        val scroll = ScrollView(this).apply { setPadding(dp(12), dp(12), dp(12), dp(16)) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        col.addView(sectionTitle("ВЕРСТАК И ПОЛЕВОЙ КРАФТ"))

        recipes.forEach { rec ->
            val canCraft = rec.ingredients.all { (item, need) -> (inventory[item] ?: 0) >= need }
            val card = cardContainer()

            card.addView(TextView(this).apply {
                text = "${rec.result} (${rec.desc})"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(cText)
            })

            val ingLine = rec.ingredients.entries.joinToString("  •  ") { (k, v) ->
                val have = inventory[k] ?: 0
                "$k: $have/$v"
            }
            card.addView(TextView(this).apply {
                text = ingLine
                textSize = 12f
                setTextColor(if (canCraft) cRad else cMuted)
                setPadding(0, dp(4), 0, dp(8))
            })

            card.addView(actionButton(
                if (canCraft) "СКРАФТИТЬ «${rec.result.uppercase()}»" else "НЕДОСТАТОЧНО МАТЕРИАЛОВ",
                if (canCraft) cOlive else cPanelAlt
            ) {
                if (canCraft) craft(rec)
            })
            col.addView(card)
        }

        scroll.addView(col)
        mainContentFrame.addView(scroll)
    }

    // ==================== ВКЛАДКА 4: ПЕРСОНАЖ ====================

    private fun renderSurvivorScreen() {
        val scroll = ScrollView(this).apply { setPadding(dp(12), dp(12), dp(12), dp(16)) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val gearCard = cardContainer()
        gearCard.addView(sectionTitle("ЭКИПИРОВКА ВЫЖИВШЕГО"))
        gearCard.addView(gearSlotRow("Оружие в руках", equippedWeapon))
        gearCard.addView(gearSlotRow("Броня", equippedArmor))
        gearCard.addView(gearSlotRow("Защита дыхания", equippedMask))
        gearCard.addView(gearSlotRow("Фонарь", if (hasFlashlight) "Активен (+15% обыск)" else "Нет"))
        gearCard.addView(gearSlotRow("Патроны в подсумке", "${inventory["Патроны"] ?: 0} шт."))
        col.addView(gearCard)

        val sysCard = cardContainer()
        sysCard.addView(sectionTitle("УПРАВЛЕНИЕ ПРОГРЕССОМ"))
        sysCard.addView(TextView(this).apply {
            text = "Игра автоматически сохраняется после каждого перехода, обыска и боя."
            textSize = 12f
            setTextColor(cMuted)
            setPadding(0, dp(4), 0, dp(10))
        })
        sysCard.addView(actionButton("НАЧАТЬ НОВУЮ ИГРУ С ДНЯ 1", cRust) {
            getSharedPreferences("dayzero_save", Context.MODE_PRIVATE).edit().clear().apply()
            day = 1; hour = 9; hp = 100; satiety = 82; water = 78; radiation = 4; energy = 95
            currentLocIndex = 0; selectedLocIndex = 0
            equippedArmor = "Нет"; equippedMask = "Нет"; hasFlashlight = false
            currentEnemy = null
            initDefaultWorld()
            saveGame()
            activeTab = 0
            renderAll()
        })
        col.addView(sysCard)

        scroll.addView(col)
        mainContentFrame.addView(scroll)
    }

    private fun gearSlotRow(slot: String, value: String): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(5), 0, dp(5))
            addView(TextView(this@MainActivity).apply {
                text = slot
                textSize = 13f
                setTextColor(cMuted)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = value
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(cText)
            })
        }
    }

    // ==================== ЭКРАН ТАКТИЧЕСКОГО БОЯ (ОД) ====================

    private fun renderCombatScreen(enemy: Enemy) {
        val scroll = ScrollView(this).apply { setPadding(dp(12), dp(12), dp(12), dp(16)) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Визуальная сцена боя (Canvas)
        val arena = CombatArenaView(this, enemy).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(170)
            ).apply { bottomMargin = dp(10) }
        }
        col.addView(arena)

        // Панель Очков Действия (ОД)
        val apCard = cardContainer()
        val apRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        apRow.addView(TextView(this).apply {
            text = "ОЧКИ ДЕЙСТВИЯ (ОД): $actionPoints / $maxActionPoints"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cAmber)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        apCard.addView(apRow)

        apCard.addView(actionButton(
            "БЫСТРАЯ АТАКА — $equippedWeapon (2 ОД)",
            if (actionPoints >= 2) cRust else cPanelAlt
        ) { combatAction(1) })

        apCard.addView(actionButton(
            "ПРИЦЕЛЬНЫЙ ВЫСТРЕЛ / УДАР (3 ОД)",
            if (actionPoints >= 3) cAmber else cPanelAlt
        ) { combatAction(2) })

        val medsCount = (inventory["Бинт"] ?: 0) + (inventory["Аптечка АИ-2"] ?: 0)
        apCard.addView(actionButton(
            "ПЕРЕВЯЗКА В БОЮ (2 ОД, мед: $medsCount)",
            if (actionPoints >= 2 && medsCount > 0) cOlive else cPanelAlt
        ) { combatAction(3) })

        apCard.addView(actionButton(
            "ПОПЫТАТЬСЯ ОТСТУПИТЬ (3 ОД)",
            if (actionPoints >= 3) cPanelAlt else cBgDark
        ) { combatAction(4) })

        apCard.addView(actionButton("ЗАВЕРШИТЬ ХОД", cBgDark) {
            endPlayerTurn()
        })

        col.addView(apCard)

        // Лог боя
        val logCard = cardContainer()
        logMessages.take(4).forEachIndexed { i, msg ->
            logCard.addView(TextView(this).apply {
                text = msg
                textSize = 12f
                setTextColor(if (i == 0) cText else cMuted)
                setPadding(0, dp(2), 0, dp(2))
            })
        }
        col.addView(logCard)

        scroll.addView(col)
        mainContentFrame.addView(scroll)
    }

    private fun renderDeathScreen() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        box.addView(TextView(this).apply {
            text = "ВЫ ПОГИБЛИ В ПУСТОШИ"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E05A47"))
            gravity = Gravity.CENTER
        })
        box.addView(TextView(this).apply {
            text = "Прожито дней: $day\nЛокация: ${locations[currentLocIndex].name}"
            textSize = 14f
            setTextColor(cMuted)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(24))
        })
        box.addView(actionButton("НАЧАТЬ ЗАНОВО", cRust) {
            getSharedPreferences("dayzero_save", Context.MODE_PRIVATE).edit().clear().apply()
            day = 1; hour = 9; hp = 100; satiety = 82; water = 78; radiation = 4; energy = 95
            currentLocIndex = 0; selectedLocIndex = 0
            equippedArmor = "Нет"; equippedMask = "Нет"; hasFlashlight = false
            currentEnemy = null
            initDefaultWorld()
            saveGame()
            activeTab = 0
            renderAll()
        })
        mainContentFrame.addView(box)
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ UI-КОМПОНЕНТЫ ====================

    private fun cardContainer(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxDrawable(cPanel, cBorder, 10f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
    }

    private fun sectionTitle(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cMuted)
            setPadding(0, 0, 0, dp(6))
        }
    }

    private fun actionButton(label: String, fillColor: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cText)
            gravity = Gravity.CENTER
            background = boxDrawable(fillColor, cBorder, 8f)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(5) }
            setOnClickListener { onClick() }
        }
    }

    private fun boxDrawable(fill: Int, stroke: Int, radiusDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            setStroke(dp(1), stroke)
            cornerRadius = radiusDp * resources.displayMetrics.density
        }
    }

    // ==================== КАСТОМНАЯ 2D-КАРТА ПУСТОШИ ====================

    inner class WastelandMapView(context: Context) : View(context) {
        var onSelectLocation: ((Int) -> Unit)? = null

        private var panX = -120f
        private var panY = -280f
        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private var downX = 0f
        private var downY = 0f

        private val worldSize = 1100f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dashEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.save()
            canvas.translate(panX, panY)

            // 1. Фон земли пустоши
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#181E17")
            canvas.drawRect(0f, 0f, worldSize, worldSize, paint)

            // 2. Топографическая сетка
            paint.color = Color.parseColor("#222A21")
            paint.strokeWidth = 1.5f
            for (i in 0..11) {
                val pos = i * 100f
                canvas.drawLine(pos, 0f, pos, worldSize, paint)
                canvas.drawLine(0f, pos, worldSize, pos, paint)
            }

            // 3. Река через карту
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#1C3542")
            paint.strokeWidth = 26f
            val river = Path().apply {
                moveTo(0f, 480f)
                cubicTo(320f, 440f, 540f, 560f, 1100f, 360f)
            }
            canvas.drawPath(river, paint)

            // 4. Лесные массивы (векторные ели)
            val trees = listOf(
                220f to 660f, 250f to 680f, 280f to 640f,
                410f to 510f, 440f to 530f, 380f to 490f,
                660f to 310f, 690f to 340f, 720f to 290f,
                160f to 390f, 190f to 420f
            )
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#253622")
            for ((tx, ty) in trees) {
                val tree = Path().apply {
                    moveTo(tx, ty - 18f)
                    lineTo(tx - 12f, ty + 10f)
                    lineTo(tx + 12f, ty + 10f)
                    close()
                }
                canvas.drawPath(tree, paint)
            }

            // 5. Сеть дорог между локациями
            val roads = listOf(
                0 to 1, 1 to 2, 1 to 3, 1 to 4, 2 to 3, 2 to 5, 3 to 5, 3 to 6, 5 to 6
            )
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#3D3A32")
            paint.strokeWidth = 6f
            for ((a, b) in roads) {
                canvas.drawLine(
                    locations[a].mapX, locations[a].mapY,
                    locations[b].mapX, locations[b].mapY, paint
                )
            }

            // 6. Пунктирный маршрут от игрока к выбранной цели
            if (selectedLocIndex != currentLocIndex) {
                val from = locations[currentLocIndex]
                val to = locations[selectedLocIndex]
                paint.color = cAmber
                paint.strokeWidth = 4f
                paint.pathEffect = dashEffect
                canvas.drawLine(from.mapX, from.mapY, to.mapX, to.mapY, paint)
                paint.pathEffect = null
            }

            // 7. Зоны радиации вокруг фонящих городов
            paint.style = Paint.Style.FILL
            for (loc in locations) {
                if (loc.radPerHour >= 2.5f) {
                    paint.shader = RadialGradient(
                        loc.mapX, loc.mapY, loc.radRadius,
                        Color.parseColor("#447AB82E"),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(loc.mapX, loc.mapY, loc.radRadius, paint)
                    paint.shader = null
                }
            }

            // 8. Узлы локаций и названия
            locations.forEachIndexed { idx, loc ->
                val isSelected = idx == selectedLocIndex
                val isCurrent = idx == currentLocIndex

                if (isSelected) {
                    paint.style = Paint.Style.STROKE
                    paint.color = cAmber
                    paint.strokeWidth = 3f
                    canvas.drawCircle(loc.mapX, loc.mapY, 22f, paint)
                }

                paint.style = Paint.Style.FILL
                paint.color = when {
                    isCurrent -> cOliveBright
                    loc.radPerHour >= 8f -> Color.parseColor("#B5382A")
                    else -> Color.parseColor("#2B332A")
                }
                canvas.drawCircle(loc.mapX, loc.mapY, 13f, paint)

                paint.style = Paint.Style.STROKE
                paint.color = cText
                paint.strokeWidth = 2f
                canvas.drawCircle(loc.mapX, loc.mapY, 13f, paint)

                // Подпись города
                paint.style = Paint.Style.FILL
                paint.color = cText
                paint.textSize = 24f
                paint.typeface = Typeface.DEFAULT_BOLD
                canvas.drawText(loc.name, loc.mapX + 18f, loc.mapY + 8f, paint)
            }

            // 9. Маркер игрока
            val pLoc = locations[currentLocIndex]
            paint.style = Paint.Style.FILL
            paint.color = cAmber
            val arrow = Path().apply {
                moveTo(pLoc.mapX, pLoc.mapY - 26f)
                lineTo(pLoc.mapX - 9f, pLoc.mapY - 10f)
                lineTo(pLoc.mapX + 9f, pLoc.mapY - 10f)
                close()
            }
            canvas.drawPath(arrow, paint)

            canvas.restore()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    lastTouchY = event.y
                    downX = event.x
                    downY = event.y
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    panX += event.x - lastTouchX
                    panY += event.y - lastTouchY
                    panX = panX.coerceIn(-(worldSize - width + 80f), 80f)
                    panY = panY.coerceIn(-(worldSize - height + 80f), 80f)
                    lastTouchX = event.x
                    lastTouchY = event.y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val moveDist = hypot((event.x - downX).toDouble(), (event.y - downY).toDouble())
                    if (moveDist < 18.0) {
                        val wx = event.x - panX
                        val wy = event.y - panY
                        var bestIdx = -1
                        var bestDist = 55.0
                        locations.forEachIndexed { idx, loc ->
                            val d = hypot((wx - loc.mapX).toDouble(), (wy - loc.mapY).toDouble())
                            if (d < bestDist) {
                                bestDist = d
                                bestIdx = idx
                            }
                        }
                        if (bestIdx != -1) {
                            onSelectLocation?.invoke(bestIdx)
                        }
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    // ==================== ВИЗУАЛ АРЕНЫ БОЯ ====================

    inner class CombatArenaView(context: Context, private val enemy: Enemy) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()

            // Фон неба/руин
            paint.shader = LinearGradient(
                0f, 0f, 0f, h,
                Color.parseColor("#232922"),
                Color.parseColor("#111411"),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(0f, 0f, w, h), 18f, 18f, paint)
            paint.shader = null

            // Рамка
            paint.style = Paint.Style.STROKE
            paint.color = cBorder
            paint.strokeWidth = 3f
            canvas.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), 18f, 18f, paint)

            // Силуэт противника по центру
            val cx = w / 2f
            val cy = h * 0.56f
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#0B0D0B")

            if (enemy.type == "mutant") {
                // Силуэт мутанта-волка
                canvas.drawOval(RectF(cx - 75f, cy - 25f, cx + 65f, cy + 35f), paint)
                canvas.drawCircle(cx - 65f, cy - 22f, 24f, paint)
                // Светящиеся глаза
                paint.color = Color.parseColor("#E05A47")
                canvas.drawCircle(cx - 74f, cy - 25f, 4f, paint)
            } else {
                // Силуэт рейдера / бойца в шлеме
                canvas.drawRoundRect(RectF(cx - 42f, cy - 10f, cx + 42f, cy + 65f), 16f, 16f, paint)
                canvas.drawCircle(cx, cy - 34f, 24f, paint)
                // Визор противогаза
                paint.color = if (enemy.type == "heavy") cAmber else cRad
                canvas.drawCircle(cx - 8f, cy - 34f, 5f, paint)
                canvas.drawCircle(cx + 8f, cy - 34f, 5f, paint)
            }

            // Имя врага и полоска здоровья сверху
            paint.color = cText
            paint.textSize = 36f
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(enemy.name.uppercase(), cx, 46f, paint)

            val barW = w * 0.65f
            val left = (w - barW) / 2f
            paint.color = Color.parseColor("#2A2F2A")
            canvas.drawRoundRect(RectF(left, 62f, left + barW, 84f), 8f, 8f, paint)

            val ratio = (enemy.hp.toFloat() / enemy.maxHp).coerceIn(0f, 1f)
            paint.color = Color.parseColor("#B5382A")
            canvas.drawRoundRect(RectF(left, 62f, left + barW * ratio, 84f), 8f, 8f, paint)

            paint.color = cText
            paint.textSize = 24f
            canvas.drawText("${enemy.hp} / ${enemy.maxHp} HP", cx, 112f, paint)
            paint.textAlign = Paint.Align.LEFT
        }
    }
}
