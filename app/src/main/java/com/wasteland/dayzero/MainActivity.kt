package com.wasteland.dayzero

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    data class Location(
        val name: String,
        val description: String,
        val radPerHour: Int,
        val dangerChance: Int,
        val lootTable: List<String>
    )

    data class Enemy(
        val name: String,
        var hp: Int,
        val maxHp: Int,
        val minDmg: Int,
        val maxDmg: Int,
        val rewardLoot: String
    )

    data class Recipe(
        val result: String,
        val description: String,
        val ingredients: Map<String, Int>
    )

    private var day = 1
    private var hour = 8
    private var hp = 100
    private var satiety = 85
    private var water = 85
    private var radiation = 0
    private var energy = 100

    private var equippedWeapon = "Кулаки"
    private var hasGasMask = false

    private val inventory = mutableMapOf(
        "Консервы" to 2,
        "Грязная вода" to 2,
        "Бинт" to 1,
        "Дрова" to 1
    )

    private val locations = listOf(
        Location(
            name = "Лагерь выживших",
            description = "Укрепленный периметр у старой водонапорной башни. Здесь безопасно.",
            radPerHour = 0,
            dangerChance = 5,
            lootTable = listOf("Дрова", "Тряпки", "Грязная вода")
        ),
        Location(
            name = "Заброшенная деревня",
            description = "Полуразрушенные избы, заросшие полынью. Встречаются дикие звери.",
            radPerHour = 2,
            dangerChance = 30,
            lootTable = listOf("Дрова", "Грязная вода", "Тряпки", "Консервы", "Бинт")
        ),
        Location(
            name = "Разрушенный город",
            description = "Скелеты многоэтажек и фонящие завалы. Много ценных ресурсов и мародеров.",
            radPerHour = 5,
            dangerChance = 50,
            lootTable = listOf("Металлолом", "Консервы", "Бинт", "Патроны", "Противогаз", "Аптечка")
        ),
        Location(
            name = "Военный бункер",
            description = "Гермодвери сорваны взрывом. Смертельный фон, но внутри армейские запасы.",
            radPerHour = 11,
            dangerChance = 70,
            lootTable = listOf("Антирадин", "Аптечка", "Тушенка", "Патроны", "Охотничье ружье")
        )
    )

    private val recipes = listOf(
        Recipe("Чистая вода", "+35 Жажда, -5 Радиация", mapOf("Грязная вода" to 1, "Дрова" to 1)),
        Recipe("Бинт", "+20 Здоровье", mapOf("Тряпки" to 2)),
        Recipe("Самодельное копье", "Оружие (урон 14–20)", mapOf("Металлолом" to 2, "Тряпки" to 1)),
        Recipe("Угольный фильтр", "-15 Радиация", mapOf("Тряпки" to 2, "Дрова" to 1))
    )

    private var currentLocationIndex = 1
    private var currentTab = 0 // 0 = Локация, 1 = Инвентарь, 2 = Крафт
    private var currentEnemy: Enemy? = null
    private val eventLog = mutableListOf<String>()

    private lateinit var rootContainer: LinearLayout

    // Цветовая палитра пустоши
    private val bgMain = Color.parseColor("#121412")
    private val bgCard = Color.parseColor("#1C201C")
    private val borderCard = Color.parseColor("#343B34")
    private val accentOlive = Color.parseColor("#4B6028")
    private val accentRust = Color.parseColor("#9E471E")
    private val textPrimary = Color.parseColor("#E2E6DF")
    private val textMuted = Color.parseColor("#949C90")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(bgMain)
            isFillViewport = true
        }

        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 48)
        }

        scrollView.addView(rootContainer)
        setContentView(scrollView)

        addLog("День 1. Вы очнулись в пустоши. Нужно найти воду и припасы.")
        render()
    }

    private fun addLog(message: String) {
        val timePrefix = String.format("[Д%d %02d:00] ", day, hour)
        eventLog.add(0, timePrefix + message)
        if (eventLog.size > 10) {
            eventLog.removeAt(eventLog.lastIndex)
        }
    }

    private fun advanceTime(hours: Int) {
        val loc = locations[currentLocationIndex]
        repeat(hours) {
            hour++
            if (hour >= 24) {
                hour = 0
                day++
            }
            satiety = max(0, satiety - 3)
            water = max(0, water - 4)

            val radGain = if (hasGasMask) (loc.radPerHour * 0.4).toInt() else loc.radPerHour
            radiation = min(100, radiation + radGain)

            if (satiety == 0) hp = max(0, hp - 4)
            if (water == 0) hp = max(0, hp - 6)
            if (radiation >= 50) hp = max(0, hp - (radiation / 20))
        }
    }

    private fun addItem(name: String, count: Int = 1) {
        inventory[name] = (inventory[name] ?: 0) + count
    }

    private fun removeItem(name: String, count: Int = 1): Boolean {
        val current = inventory[name] ?: 0
        if (current < count) return false
        if (current == count) inventory.remove(name) else inventory[name] = current - count
        return true
    }

    private fun scavenge() {
        if (energy < 15) {
            addLog("Слишком мало энергии для обыска. Разведите костер и отдохните.")
            render()
            return
        }

        energy = max(0, energy - 15)
        advanceTime(2)
        if (hp <= 0) {
            addLog("Вы погибли от истощения и лучевой болезни...")
            render()
            return
        }

        val loc = locations[currentLocationIndex]
        val roll = Random.nextInt(100)

        if (roll < loc.dangerChance) {
            spawnEnemy(loc)
        } else if (roll < 85) {
            val found = loc.lootTable.random()
            val amount = if (found == "Патроны") Random.nextInt(2, 6) else 1
            addItem(found, amount)
            addLog("Обыск (${loc.name}): найдено «$found» x$amount.")
        } else {
            addLog("Вы перерыли завалы в «${loc.name}», но ничего полезного не нашли.")
        }
        render()
    }

    private fun spawnEnemy(loc: Location) {
        currentEnemy = when (loc.name) {
            "Военный бункер" -> Enemy("Тяжелый мародер", 65, 65, 14, 22, "Аптечка")
            "Разрушенный город" -> Enemy("Вооруженный бандит", 45, 45, 9, 16, "Консервы")
            else -> Enemy("Радиоактивный волк", 30, 30, 6, 12, "Тряпки")
        }
        addLog("ТРЕВОГА! На вас напал: ${currentEnemy!!.name}!")
    }

    private fun attackEnemy() {
        val enemy = currentEnemy ?: return
        val dmg = when (equippedWeapon) {
            "Охотничье ружье" -> {
                if (removeItem("Патроны", 1)) {
                    Random.nextInt(28, 42)
                } else {
                    addLog("Нет патронов! Вы бьете прикладом.")
                    Random.nextInt(10, 15)
                }
            }
            "Самодельное копье" -> Random.nextInt(14, 21)
            else -> Random.nextInt(6, 11)
        }

        enemy.hp = max(0, enemy.hp - dmg)
        addLog("Вы нанесли ${enemy.name} $dmg урона ($equippedWeapon).")

        if (enemy.hp == 0) {
            addItem(enemy.rewardLoot, 1)
            addLog("Враг повержен! Трофей: «${enemy.rewardLoot}».")
            currentEnemy = null
            render()
            return
        }

        val enemyDmg = Random.nextInt(enemy.minDmg, enemy.maxDmg + 1)
        hp = max(0, hp - enemyDmg)
        addLog("${enemy.name} атакует в ответ и наносит $enemyDmg урона!")
        if (hp == 0) {
            addLog("Вы пали в бою...")
            currentEnemy = null
        }
        render()
    }

    private fun fleeCombat() {
        val enemy = currentEnemy ?: return
        if (energy >= 10 && Random.nextInt(100) < 65) {
            energy -= 10
            addLog("Вы бросились наутек и оторвались от ${enemy.name}!")
            currentEnemy = null
        } else {
            val dmg = Random.nextInt(enemy.minDmg, enemy.maxDmg + 1)
            hp = max(0, hp - dmg)
            addLog("Сбежать не удалось! ${enemy.name} ударил в спину (-$dmg HP).")
            if (hp == 0) currentEnemy = null
        }
        render()
    }

    private fun restAtCamp() {
        val hasWood = removeItem("Дрова", 1)
        advanceTime(4)
        if (hp <= 0) {
            addLog("Вы не пережили эту ночь...")
            render()
            return
        }
        if (hasWood) {
            energy = min(100, energy + 55)
            hp = min(100, hp + 15)
            addLog("Вы согрелись у костра (использованы Дрова). Энергия и силы восстановлены.")
        } else {
            energy = min(100, energy + 30)
            addLog("Холодный привал без костра. Энергия частично восстановлена.")
        }
        render()
    }

    private fun travelTo(index: Int) {
        if (energy < 10) {
            addLog("Нет сил на переход. Нужно отдохнуть.")
            render()
            return
        }
        energy -= 10
        currentLocationIndex = index
        advanceTime(2)
        val loc = locations[index]
        addLog("Вы добрались до локации «${loc.name}».")
        if (hp <= 0) addLog("Вы погибли в пути...")
        render()
    }

    private fun useItem(item: String) {
        when (item) {
            "Чистая вода" -> if (removeItem(item)) {
                water = min(100, water + 35)
                radiation = max(0, radiation - 5)
                addLog("Вы выпили чистой воды (+35 Жажда, -5 Радиация).")
            }
            "Грязная вода" -> if (removeItem(item)) {
                water = min(100, water + 25)
                radiation = min(100, radiation + 8)
                addLog("Вы выпили грязную воду (+25 Жажда, +8 Радиация).")
            }
            "Консервы" -> if (removeItem(item)) {
                satiety = min(100, satiety + 30)
                water = min(100, water + 10)
                addLog("Вы съели консервы (+30 Сытость, +10 Жажда).")
            }
            "Тушенка" -> if (removeItem(item)) {
                satiety = min(100, satiety + 50)
                hp = min(100, hp + 15)
                addLog("Отличная армейская тушенка (+50 Сытость, +15 HP).")
            }
            "Бинт" -> if (removeItem(item)) {
                hp = min(100, hp + 20)
                addLog("Раны перевязаны (+20 HP).")
            }
            "Аптечка" -> if (removeItem(item)) {
                hp = min(100, hp + 50)
                addLog("Использована аптечка (+50 HP).")
            }
            "Антирадин" -> if (removeItem(item)) {
                radiation = max(0, radiation - 45)
                water = max(0, water - 10)
                addLog("Принят антирадин (-45 Радиация, -10 Жажда).")
            }
            "Угольный фильтр" -> if (removeItem(item)) {
                radiation = max(0, radiation - 15)
                addLog("Вы использовали угольный фильтр (-15 Радиация).")
            }
            "Противогаз" -> if (removeItem(item)) {
                hasGasMask = true
                addLog("Вы надели противогаз! Защита от радиации +60%.")
            }
            "Самодельное копье", "Охотничье ружье" -> {
                equippedWeapon = item
                addLog("Экипировано оружие: $item.")
            }
            else -> addLog("«$item» используется для крафта или костра.")
        }
        render()
    }

    private fun craftRecipe(recipe: Recipe) {
        for ((ing, req) in recipe.ingredients) {
            if ((inventory[ing] ?: 0) < req) {
                addLog("Не хватает ресурсов для «${recipe.result}».")
                render()
                return
            }
        }
        for ((ing, req) in recipe.ingredients) {
            removeItem(ing, req)
        }
        addItem(recipe.result, 1)
        addLog("Скрафчено: «${recipe.result}»!")
        render()
    }

    private fun resetGame() {
        day = 1
        hour = 8
        hp = 100
        satiety = 85
        water = 85
        radiation = 0
        energy = 100
        equippedWeapon = "Кулаки"
        hasGasMask = false
        inventory.clear()
        inventory["Консервы"] = 2
        inventory["Грязная вода"] = 2
        inventory["Бинт"] = 1
        inventory["Дрова"] = 1
        currentLocationIndex = 1
        currentTab = 0
        currentEnemy = null
        eventLog.clear()
        addLog("Новая попытка выжить. День 1.")
        render()
    }

    private fun render() {
        rootContainer.removeAllViews()

        // 1. Заголовок и время
        val header = TextView(this).apply {
            text = String.format("DAY ZERO: ПУСТОШЬ  |  День %d, %02d:00", day, hour)
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textPrimary)
            setPadding(0, 0, 0, 16)
        }
        rootContainer.addView(header)

        // 2. Карточка показателей выживания
        val statsCard = createCard()
        statsCard.addView(createStatRow("Здоровье", hp, Color.parseColor("#B5382A")))
        statsCard.addView(createStatRow("Сытость", satiety, Color.parseColor("#8A6D2F")))
        statsCard.addView(createStatRow("Жажда", water, Color.parseColor("#2B6C8C")))
        statsCard.addView(createStatRow("Радиация", radiation, Color.parseColor("#6B8E23")))
        statsCard.addView(createStatRow("Энергия", energy, Color.parseColor("#5C6B73")))

        val gearText = TextView(this).apply {
            val maskStatus = if (hasGasMask) "Противогаз (активен)" else "Нет защиты"
            val ammo = inventory["Патроны"] ?: 0
            text = "Оружие: $equippedWeapon (патроны: $ammo) | Защита: $maskStatus"
            textSize = 12f
            setTextColor(textMuted)
            setPadding(0, 10, 0, 0)
        }
        statsCard.addView(gearText)
        rootContainer.addView(statsCard)

        // 3. Журнал событий
        val logCard = createCard()
        val logTitle = TextView(this).apply {
            text = "ЖУРНАЛ ВЫЖИВАНИЯ"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
            setPadding(0, 0, 0, 8)
        }
        logCard.addView(logTitle)

        eventLog.take(5).forEachIndexed { idx, line ->
            val tv = TextView(this).apply {
                text = line
                textSize = 13f
                setTextColor(if (idx == 0) textPrimary else textMuted)
                setPadding(0, 2, 0, 2)
            }
            logCard.addView(tv)
        }
        rootContainer.addView(logCard)

        // 4. Экран смерти / Боя / Вкладок
        if (hp <= 0) {
            val deadCard = createCard()
            val deadText = TextView(this).apply {
                text = "ВЫ ПОГИБЛИ\nПрожито дней: $day"
                textSize = 18f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#D94A38"))
                setPadding(0, 24, 0, 24)
            }
            deadCard.addView(deadText)
            deadCard.addView(createButton("НАЧАТЬ ЗАНОВО", accentRust) { resetGame() })
            rootContainer.addView(deadCard)
            return
        }

        val enemy = currentEnemy
        if (enemy != null) {
            renderCombat(enemy)
            return
        }

        // Навигация вкладок
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 12)
        }
        val tabs = listOf("ЛОКАЦИЯ", "ИНВЕНТАРЬ (${inventory.values.sum()})", "КРАФТ")
        tabs.forEachIndexed { index, title ->
            val btn = Button(this).apply {
                text = title
                textSize = 12f
                setTextColor(textPrimary)
                background = roundRect(if (currentTab == index) accentOlive else bgCard, borderCard)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(4, 0, 4, 0)
                }
                setOnClickListener {
                    currentTab = index
                    render()
                }
            }
            tabBar.addView(btn)
        }
        rootContainer.addView(tabBar)

        when (currentTab) {
            0 -> renderLocationTab()
            1 -> renderInventoryTab()
            2 -> renderCraftTab()
        }
    }

    private fun renderCombat(enemy: Enemy) {
        val card = createCard()
        val title = TextView(this).apply {
            text = "БОЙ: ${enemy.name.uppercase()}"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E05A47"))
            setPadding(0, 0, 0, 8)
        }
        card.addView(title)

        val enemyHpPercent = ((enemy.hp.toFloat() / enemy.maxHp) * 100).toInt()
        card.addView(createStatRow("HP врага (${enemy.hp}/${enemy.maxHp})", enemyHpPercent, Color.parseColor("#B5382A")))

        card.addView(createButton("АТАКОВАТЬ ($equippedWeapon)", accentRust) { attackEnemy() })

        if ((inventory["Бинт"] ?: 0) > 0) {
            card.addView(createButton("ПЕРЕВЯЗАТЬ РАНЫ (Бинт: ${inventory["Бинт"]})", accentOlive) {
                useItem("Бинт")
            })
        }
        if ((inventory["Аптечка"] ?: 0) > 0) {
            card.addView(createButton("АПТЕЧКА (${inventory["Аптечка"]})", accentOlive) {
                useItem("Аптечка")
            })
        }
        card.addView(createButton("ПОПЫТАТЬСЯ СБЕЖАТЬ (-10 Энергии)", bgMain) { fleeCombat() })
        rootContainer.addView(card)
    }

    private fun renderLocationTab() {
        val loc = locations[currentLocationIndex]
        val card = createCard()

        val title = TextView(this).apply {
            text = loc.name
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textPrimary)
        }
        val info = TextView(this).apply {
            text = "${loc.description}\nФон радиации: +${loc.radPerHour}/ч | Риск засады: ${loc.dangerChance}%"
            textSize = 13f
            setTextColor(textMuted)
            setPadding(0, 6, 0, 16)
        }
        card.addView(title)
        card.addView(info)

        card.addView(createButton("ОБЫСКАТЬ ЛОКАЦИЮ (2ч, -15 Энергии)", accentOlive) { scavenge() })
        card.addView(createButton("ОТДОХНУТЬ У КОСТРА (4ч, +Энергия)", bgMain) { restAtCamp() })
        rootContainer.addView(card)

        // Переходы в другие зоны
        val mapCard = createCard()
        val mapTitle = TextView(this).apply {
            text = "ПЕРЕХОД В ДРУГУЮ ЗОНУ (2ч, -10 Энергии)"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textMuted)
            setPadding(0, 0, 0, 8)
        }
        mapCard.addView(mapTitle)

        locations.forEachIndexed { index, target ->
            if (index != currentLocationIndex) {
                mapCard.addView(createButton("→ ${target.name} (Рад: +${target.radPerHour}/ч)", bgMain) {
                    travelTo(index)
                })
            }
        }
        rootContainer.addView(mapCard)
    }

    private fun renderInventoryTab() {
        val card = createCard()
        if (inventory.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Рюкзак пуст."
                setTextColor(textMuted)
            }
            card.addView(empty)
        } else {
            inventory.forEach { (item, count) ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 8, 0, 8)
                }
                val label = TextView(this).apply {
                    text = "$item  ×$count"
                    textSize = 14f
                    setTextColor(textPrimary)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val useBtn = Button(this).apply {
                    text = "ИСПОЛЬЗ."
                    textSize = 11f
                    setTextColor(textPrimary)
                    background = roundRect(accentOlive, borderCard)
                    setOnClickListener { useItem(item) }
                }
                row.addView(label)
                row.addView(useBtn)
                card.addView(row)
            }
        }
        rootContainer.addView(card)
    }

    private fun renderCraftTab() {
        val card = createCard()
        recipes.forEach { recipe ->
            val reqText = recipe.ingredients.entries.joinToString(", ") { "${it.key} x${it.value}" }
            val block = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 8, 0, 12)
            }
            val title = TextView(this).apply {
                text = "${recipe.result} (${recipe.description})"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textPrimary)
            }
            val sub = TextView(this).apply {
                text = "Нужно: $reqText"
                textSize = 12f
                setTextColor(textMuted)
                setPadding(0, 2, 0, 6)
            }
            block.addView(title)
            block.addView(sub)
            block.addView(createButton("СКРАФТИТЬ", accentOlive) { craftRecipe(recipe) })
            card.addView(block)
        }
        rootContainer.addView(card)
    }

    private fun createCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(bgCard, borderCard)
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, 16)
            }
        }
    }

    private fun createStatRow(label: String, value: Int, barColor: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 4, 0, 4)
        }
        val tv = TextView(this).apply {
            text = String.format("%-10s %3d%%", label, value)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(340, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val barBg = FrameLayout(this).apply {
            setBackgroundColor(bgMain)
            layoutParams = LinearLayout.LayoutParams(0, 18, 1f)
        }
        val fill = View(this).apply {
            setBackgroundColor(barColor)
            val widthRatio = max(0, min(100, value)) / 100f
            layoutParams = FrameLayout.LayoutParams(
                (450 * widthRatio).toInt(),
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        barBg.addView(fill)
        row.addView(tv)
        row.addView(barBg)
        return row
    }

    private fun createButton(label: String, fillColor: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 13f
            setTextColor(textPrimary)
            background = roundRect(fillColor, borderCard)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 6, 0, 6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun roundRect(fill: Int, stroke: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            setStroke(2, stroke)
            cornerRadius = 12f
        }
    }
}
