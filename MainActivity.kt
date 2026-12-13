package com.studyplanner.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences("study_planner_v2", MODE_PRIVATE) }
    private lateinit var content: LinearLayout
    private var selected = "Home"
    private val navigationHistory = ArrayDeque<String>()

    // Timer state
    private var timer: CountDownTimer? = null
    private var isTimerRunning = false
    private var currentModeMinutes = 25
    private var remainingMs = 25 * 60 * 1000L
    private var timerLabel: TextView? = null
    private var timerStatusLabel: TextView? = null
    private var startPauseBtn: Button? = null

    // Filters
    private var taskFilter = "All" // All, Pending, Done
    private var routineDayFilter = "All"
    private var flashcardIndex = 0
    private var flashcardFlipped = false

    // Dynamic Theme Colors
    private var isDark = false
    private val primaryColor get() = if (isDark) Color.rgb(96, 165, 250) else Color.rgb(25, 92, 190)
    private val toolbarColor get() = if (isDark) Color.rgb(17, 24, 39) else Color.rgb(25, 92, 190)
    private val bgColor get() = if (isDark) Color.rgb(11, 15, 25) else Color.rgb(245, 247, 251)
    private val cardColor get() = if (isDark) Color.rgb(30, 41, 59) else Color.WHITE
    private val textPrimary get() = if (isDark) Color.rgb(243, 244, 246) else Color.rgb(30, 41, 59)
    private val textSecondary get() = if (isDark) Color.rgb(156, 163, 175) else Color.rgb(100, 116, 139)
    private val inputBgColor get() = if (isDark) Color.rgb(51, 65, 85) else Color.rgb(238, 244, 255)
    private val borderColor get() = if (isDark) Color.rgb(51, 65, 85) else Color.rgb(226, 232, 240)
    private val accentGreen get() = Color.rgb(16, 185, 129)
    private val accentOrange get() = Color.rgb(245, 158, 11)
    private val accentRed get() = Color.rgb(239, 68, 68)
    private val accentPurple get() = Color.rgb(139, 92, 246)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isDark = prefs.getBoolean("dark_mode", false)
        updateStreak()
        createNotificationChannel()
        requestNotificationPermission()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goBack()
            }
        })
        showScreen()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
    }

    private fun updateStreak() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val lastDate = prefs.getString("last_open_date", "")
        var streak = prefs.getInt("study_streak", 0)
        if (lastDate != today) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val yesterday = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            streak = if (lastDate == yesterday) streak + 1 else 1
            prefs.edit().putString("last_open_date", today).putInt("study_streak", streak).apply()
        }
    }

    private fun navigateTo(destination: String) {
        if (destination == selected) return
        navigationHistory.addLast(selected)
        selected = destination
        showScreen()
    }

    private fun goBack() {
        if (navigationHistory.isNotEmpty()) {
            selected = navigationHistory.removeLast()
            showScreen()
        } else if (selected != "Home") {
            selected = "Home"
            showScreen()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Exit Study Planner?")
                .setMessage("আপনি কি অ্যাপ থেকে বের হতে চান?")
                .setPositiveButton("Exit") { _, _ -> finish() }
                .setNegativeButton("Stay", null)
                .show()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun showScreen() {
        window.statusBarColor = toolbarColor

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
        }

        // ==================== TOP TOOLBAR ====================
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(8), dp(6), dp(8))
            setBackgroundColor(toolbarColor)
            elevation = dp(4).toFloat()
        }

        // Back Button (Shows arrow when not on Home or has history, otherwise Home icon)
        val canGoBack = navigationHistory.isNotEmpty() || selected != "Home"
        val backBtn = ImageButton(this).apply {
            setImageResource(
                if (canGoBack) android.R.drawable.ic_media_previous
                else android.R.drawable.ic_menu_today
            )
            contentDescription = if (canGoBack) "Back" else "Dashboard"
            setColorFilter(Color.WHITE)
            background = ColorDrawable(Color.TRANSPARENT)
            setOnClickListener {
                if (canGoBack) goBack() else toast("Study Planner Dashboard")
            }
        }
        toolbar.addView(backBtn, LinearLayout.LayoutParams(dp(44), dp(44)))

        // Title & Subtitle
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
        }
        titleBox.addView(TextView(this).apply {
            text = "Study Planner"
            textSize = 19f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        })
        titleBox.addView(TextView(this).apply {
            text = "Sajib Ahmed • ${getBengaliTitle(selected)}"
            textSize = 12f
            setTextColor(Color.rgb(219, 234, 254))
        })
        toolbar.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))

        // Toolbar Action 1: Search
        val searchBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_search)
            contentDescription = "Search"
            setColorFilter(Color.WHITE)
            background = ColorDrawable(Color.TRANSPARENT)
            setOnClickListener { showGlobalSearchDialog() }
        }
        toolbar.addView(searchBtn, LinearLayout.LayoutParams(dp(42), dp(42)))

        // Toolbar Action 2: Theme Toggle (Dark/Light)
        val themeBtn = TextView(this).apply {
            text = if (isDark) "☀️" else "🌙"
            textSize = 18f
            gravity = Gravity.CENTER
            setOnClickListener {
                isDark = !isDark
                prefs.edit().putBoolean("dark_mode", isDark).apply()
                showScreen()
            }
        }
        toolbar.addView(themeBtn, LinearLayout.LayoutParams(dp(40), dp(42)))

        // Toolbar Action 3: 3-Dot Overflow Menu
        val menuBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_more)
            contentDescription = "Menu"
            setColorFilter(Color.WHITE)
            background = ColorDrawable(Color.TRANSPARENT)
            setOnClickListener { showToolbarOverflowMenu(this) }
        }
        toolbar.addView(menuBtn, LinearLayout.LayoutParams(dp(44), dp(44)))

        root.addView(toolbar)

        // ==================== MAIN SCROLL CONTENT ====================
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // ==================== BOTTOM NAVIGATION BAR ====================
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(cardColor)
            setPadding(dp(4), dp(6), dp(4), dp(6))
            elevation = dp(8).toFloat()
        }
        val navTabs = listOf(
            Triple("Home", "🏠", "Home"),
            Triple("Routine", "📅", "Routine"),
            Triple("Tasks", "✅", "Tasks"),
            Triple("Timer", "⏱️", "Timer"),
            Triple("More", "☰", "Menu")
        )
        for ((dest, icon, label) in navTabs) {
            val isActive = selected == dest || (dest == "More" && selected !in listOf("Home", "Routine", "Tasks", "Timer"))
            val tab = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(4), dp(4), dp(4))
                background = GradientDrawable().apply {
                    setColor(if (isActive) inputBgColor else Color.TRANSPARENT)
                    cornerRadius = dp(10).toFloat()
                }
                setOnClickListener {
                    if (dest == "More") showToolbarOverflowMenu(this)
                    else navigateTo(dest)
                }
            }
            tab.addView(TextView(this).apply {
                text = icon
                textSize = 16f
                gravity = Gravity.CENTER
            })
            tab.addView(TextView(this).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(if (isActive) primaryColor else textSecondary)
                setTypeface(null, if (isActive) Typeface.BOLD else Typeface.NORMAL)
            })
            bottomBar.addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(bottomBar)

        setContentView(root)

        when (selected) {
            "Home" -> screenHome()
            "Routine" -> screenRoutine()
            "Tasks" -> screenTasks()
            "Timer" -> screenTimer()
            "Subjects" -> screenSubjects()
            "Exams" -> screenExams()
            "Flashcards" -> screenFlashcards()
            "Notes" -> screenNotes()
            "Progress" -> screenProgress()
            "Backup" -> screenBackup()
            "Settings" -> screenSettings()
            "About" -> screenAbout()
        }
    }

    private fun getBengaliTitle(screen: String): String = when (screen) {
        "Home" -> "Dashboard"
        "Routine" -> "পড়ার রুটিন"
        "Tasks" -> "কাজের তালিকা"
        "Timer" -> "Focus Timer"
        "Subjects" -> "বিষয় ও সিলেবাস"
        "Exams" -> "পরীক্ষার কাউন্টডাউন"
        "Flashcards" -> "ফ্ল্যাশকার্ড"
        "Notes" -> "স্টাডি নোটস"
        "Progress" -> "অগ্রগতি রিপোর্ট"
        "Backup" -> "ব্যাকআপ ও রিস্টোর"
        "Settings" -> "সেটিংস"
        "About" -> "সম্পর্কে"
        else -> screen
    }

    private fun showToolbarOverflowMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        val items = listOf(
            "🏠 Home (ড্যাশবোর্ড)" to "Home",
            "📅 Study Routine (রুটিন)" to "Routine",
            "✅ Task Manager (টাস্ক)" to "Tasks",
            "⏱️ Pomodoro Timer (টাইমার)" to "Timer",
            "📚 Subjects & Syllabus (বিষয়)" to "Subjects",
            "🎯 Exam Countdown (পরীক্ষা)" to "Exams",
            "🃏 Flashcards (ফ্ল্যাশকার্ড)" to "Flashcards",
            "📝 Study Notes (নোটস)" to "Notes",
            "📊 Progress & Analytics" to "Progress",
            "⏰ Set Quick Reminder" to "REMINDER_DIALOG",
            "💾 Backup & Restore" to "Backup",
            "⚙️ Settings (সেটিংস)" to "Settings",
            "ℹ️ About Developer" to "About"
        )
        items.forEachIndexed { index, pair ->
            popup.menu.add(0, index, index, pair.first)
        }
        popup.setOnMenuItemClickListener { item ->
            val target = items[item.itemId].second
            if (target == "REMINDER_DIALOG") {
                reminderDialog()
            } else {
                navigateTo(target)
            }
            true
        }
        popup.show()
    }

    // ==================== UI HELPER COMPONENTS ====================
    private fun createCard(paddingDp: Int = 14): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(paddingDp), dp(paddingDp), dp(paddingDp), dp(paddingDp))
            background = GradientDrawable().apply {
                setColor(cardColor)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), borderColor)
            }
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.setMargins(0, 0, 0, dp(12))
            layoutParams = lp
        }
    }

    private fun sectionHeading(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 18f
            setTextColor(primaryColor)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(10))
        })
    }

    private fun styledInput(hint: String, singleLine: Boolean = true): EditText {
        return EditText(this).apply {
            this.hint = hint
            textSize = 14f
            setTextColor(textPrimary)
            setHintTextColor(textSecondary)
            isSingleLine = singleLine
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(inputBgColor)
                cornerRadius = dp(10).toFloat()
            }
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.setMargins(0, 0, 0, dp(8))
            layoutParams = lp
        }
    }

    private fun styledButton(label: String, bg: Int = primaryColor, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(bg)
                cornerRadius = dp(10).toFloat()
            }
            val lp = LinearLayout.LayoutParams(-1, dp(44))
            lp.setMargins(0, dp(4), 0, dp(6))
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun badge(text: String, bg: Int): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 11f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                setColor(bg)
                cornerRadius = dp(6).toFloat()
            }
        }
    }

    // ==================== 1. HOME / DASHBOARD ====================
    private fun screenHome() {
        val tasks = loadList("tasks")
        var done = 0
        for (i in 0 until tasks.length()) if (tasks.optJSONObject(i)?.optBoolean("done") == true) done++
        val streak = prefs.getInt("study_streak", 1)
        val focusMins = prefs.getInt("total_focus_minutes", 0)
        val dailyGoal = prefs.getInt("daily_goal_minutes", 120)

        // Hero Banner Card
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(25, 92, 190), Color.rgb(59, 130, 246))
            ).apply { cornerRadius = dp(16).toFloat() }
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.setMargins(0, 0, 0, dp(12))
            layoutParams = lp
        }
        val dateStr = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date())
        hero.addView(TextView(this).apply {
            text = "আসসালামু আলাইকুম, Sajib! 👋"
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        })
        hero.addView(TextView(this).apply {
            text = "$dateStr  •  🔥 $streak Day Streak"
            textSize = 13f
            setTextColor(Color.rgb(219, 234, 254))
            setPadding(0, dp(4), 0, dp(10))
        })
        val goalPercent = ((focusMins * 100) / dailyGoal.coerceAtLeast(1)).coerceIn(0, 100)
        hero.addView(TextView(this).apply {
            text = "Daily Study Goal: $focusMins / $dailyGoal mins ($goalPercent%)"
            textSize = 12f
            setTextColor(Color.WHITE)
        })
        hero.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = goalPercent
            progressTintList = ColorStateList.valueOf(Color.rgb(250, 204, 21))
            setPadding(0, dp(6), 0, 0)
        })
        content.addView(hero)

        // Stats Row
        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.setMargins(0, 0, 0, dp(12))
            layoutParams = lp
        }
        statsRow.addView(statBox("✅ Tasks", "$done/${tasks.length()}", accentGreen), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        statsRow.addView(statBox("⏱️ Focus", "${focusMins}m", primaryColor), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        statsRow.addView(statBox("📚 Subjects", "${loadList("subjects").length()}", accentPurple), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        content.addView(statsRow)

        // Motivational Quote Card
        val quotes = listOf(
            "\"সাফল্য কোনো দুর্ঘটনা নয়, এটি কঠোর পরিশ্রম ও অধ্যবসায়ের ফল।\"",
            "\"প্রতিদিন একটু একটু করে পড়াশোনা বড় সাফল্য এনে দেয়।\"",
            "\"Focus on progress, not perfection. Keep studying!\""
        )
        val quoteCard = createCard(12)
        quoteCard.addView(TextView(this).apply {
            text = "💡 Today's Motivation"
            textSize = 12f
            setTextColor(primaryColor)
            setTypeface(null, Typeface.BOLD)
        })
        quoteCard.addView(TextView(this).apply {
            text = quotes[(Calendar.getInstance().get(Calendar.DAY_OF_YEAR)) % quotes.size]
            textSize = 13f
            setTextColor(textPrimary)
            setPadding(0, dp(4), 0, 0)
        })
        content.addView(quoteCard)

        // Quick Actions Grid
        sectionHeading("Quick Access | দ্রুত অ্যাক্সেস")
        val grid1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        grid1.addView(quickTile("⏱️ Focus Timer", "25m Pomodoro") { navigateTo("Timer") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        grid1.addView(quickTile("✅ Add Task", "Manage Goals") { navigateTo("Tasks") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        content.addView(grid1)

        val grid2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        grid2.addView(quickTile("📚 Subjects", "Syllabus Tracker") { navigateTo("Subjects") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        grid2.addView(quickTile("🎯 Exams", "Countdown") { navigateTo("Exams") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        content.addView(grid2)

        val grid3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
        }
        grid3.addView(quickTile("🃏 Flashcards", "Quick Revision") { navigateTo("Flashcards") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        grid3.addView(quickTile("📝 Study Notes", "Multi-Notes") { navigateTo("Notes") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        content.addView(grid3)

        content.addView(styledButton("⏰ Set Study Reminder", accentOrange) { reminderDialog() })
    }

    private fun statBox(title: String, value: String, color: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(12))
            background = GradientDrawable().apply {
                setColor(cardColor)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), borderColor)
            }
            addView(TextView(context).apply {
                text = value
                textSize = 18f
                setTextColor(color)
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = title
                textSize = 12f
                setTextColor(textSecondary)
            })
        }
    }

    private fun quickTile(title: String, sub: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor(cardColor)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), borderColor)
            }
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = title
                textSize = 15f
                setTextColor(textPrimary)
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = sub
                textSize = 12f
                setTextColor(textSecondary)
                setPadding(0, dp(2), 0, 0)
            })
        }
    }

    // ==================== 2. WEEKLY ROUTINE ====================
    private fun screenRoutine() {
        sectionHeading("Weekly Study Routine | পড়ার রুটিন")
        val formCard = createCard()
        val subject = styledInput("Subject / বিষয় (e.g. Chemistry)")
        val days = arrayOf("Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
        val daySpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, days)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply { setColor(inputBgColor); cornerRadius = dp(10).toFloat() }
            val lp = LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(8)); layoutParams = lp
        }
        val time = styledInput("Time Slot (e.g. 07:00 PM - 08:30 PM)")
        formCard.addView(subject)
        formCard.addView(daySpinner)
        formCard.addView(time)
        formCard.addView(styledButton("＋ Add to Routine") {
            if (subject.text.isBlank() || time.text.isBlank()) {
                toast("বিষয় এবং সময় লিখুন")
                return@styledButton
            }
            val arr = loadList("routines")
            arr.put(
                JSONObject()
                    .put("subject", subject.text.toString().trim())
                    .put("day", daySpinner.selectedItem.toString())
                    .put("time", time.text.toString().trim())
            )
            saveList("routines", arr)
            toast("Routine added!")
            showScreen()
        })
        content.addView(formCard)

        // Day Filter Row
        val filterScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("All", "Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday").forEach { d ->
            val active = routineDayFilter == d
            filterRow.addView(Button(this).apply {
                text = d
                isAllCaps = false
                textSize = 12f
                setTextColor(if (active) Color.WHITE else textPrimary)
                background = GradientDrawable().apply {
                    setColor(if (active) primaryColor else cardColor)
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), borderColor)
                }
                val lp = LinearLayout.LayoutParams(-2, dp(34)); lp.setMargins(0, 0, dp(6), dp(10)); layoutParams = lp
                setOnClickListener { routineDayFilter = d; showScreen() }
            })
        }
        filterScroll.addView(filterRow)
        content.addView(filterScroll)

        val arr = loadList("routines")
        var shown = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optString("day")
            if (routineDayFilter != "All" && d != routineDayFilter) continue
            shown++
            val card = createCard(12)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(this).apply {
                text = o.optString("subject")
                textSize = 16f
                setTextColor(textPrimary)
                setTypeface(null, Typeface.BOLD)
            })
            info.addView(TextView(this).apply {
                text = "📅 $d   •   ⏰ ${o.optString("time")}"
                textSize = 13f
                setTextColor(textSecondary)
                setPadding(0, dp(3), 0, 0)
            })
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            val delBtn = TextView(this).apply {
                text = "🗑️"
                textSize = 18f
                setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener {
                    removeIndex("routines", i)
                    showScreen()
                }
            }
            row.addView(delBtn)
            card.addView(row)
            content.addView(card)
        }
        if (shown == 0) emptyState("কোনো রুটিন পাওয়া যায়নি। নতুন রুটিন যোগ করুন!")
    }

    // ==================== 3. TASK MANAGER ====================
    private fun screenTasks() {
        sectionHeading("Smart Task Manager | কাজের তালিকা")
        val formCard = createCard()
        val taskInput = styledInput("Task title / কী পড়বেন বা করবেন?")
        val subInput = styledInput("Subject / বিষয় (optional)")
        val priorities = arrayOf("High Priority 🔴", "Medium Priority 🟡", "Low Priority 🟢")
        val prioSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, priorities)
            setSelection(1)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply { setColor(inputBgColor); cornerRadius = dp(10).toFloat() }
            val lp = LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(8)); layoutParams = lp
        }
        formCard.addView(taskInput)
        formCard.addView(subInput)
        formCard.addView(prioSpinner)
        formCard.addView(styledButton("＋ Add Task") {
            if (taskInput.text.isBlank()) {
                toast("Task name লিখুন")
                return@styledButton
            }
            val prio = when (prioSpinner.selectedItemPosition) {
                0 -> "High"
                2 -> "Low"
                else -> "Medium"
            }
            val arr = loadList("tasks")
            arr.put(
                JSONObject()
                    .put("name", taskInput.text.toString().trim())
                    .put("subject", subInput.text.toString().trim())
                    .put("priority", prio)
                    .put("done", false)
            )
            saveList("tasks", arr)
            toast("Task added!")
            showScreen()
        })
        content.addView(formCard)

        // Filter tabs
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("All", "Pending", "Done").forEach { f ->
            val active = taskFilter == f
            filterRow.addView(Button(this).apply {
                text = f
                isAllCaps = false
                textSize = 12f
                setTextColor(if (active) Color.WHITE else textPrimary)
                background = GradientDrawable().apply {
                    setColor(if (active) primaryColor else cardColor)
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), borderColor)
                }
                val lp = LinearLayout.LayoutParams(0, dp(36), 1f); lp.setMargins(0, 0, dp(6), dp(10)); layoutParams = lp
                setOnClickListener { taskFilter = f; showScreen() }
            })
        }
        content.addView(filterRow)

        val arr = loadList("tasks")
        var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val isDone = o.optBoolean("done")
            if (taskFilter == "Pending" && isDone) continue
            if (taskFilter == "Done" && !isDone) continue
            count++

            val card = createCard(10)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val cb = CheckBox(this).apply {
                isChecked = isDone
                setOnCheckedChangeListener { _, checked ->
                    o.put("done", checked)
                    saveList("tasks", arr)
                }
            }
            row.addView(cb)

            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(this).apply {
                text = o.optString("name")
                textSize = 15f
                setTextColor(if (isDone) textSecondary else textPrimary)
                setTypeface(null, Typeface.BOLD)
            })
            val meta = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }
            val prio = o.optString("priority", "Medium")
            val pColor = when (prio) {
                "High" -> accentRed
                "Low" -> accentGreen
                else -> accentOrange
            }
            meta.addView(badge(prio, pColor))
            val subj = o.optString("subject")
            if (subj.isNotBlank()) {
                meta.addView(TextView(this).apply {
                    text = "  📚 $subj"
                    textSize = 12f
                    setTextColor(textSecondary)
                })
            }
            info.addView(meta)
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))

            val del = TextView(this).apply {
                text = "🗑️"
                textSize = 18f
                setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener { removeIndex("tasks", i); showScreen() }
            }
            row.addView(del)
            card.addView(row)
            content.addView(card)
        }
        if (count == 0) emptyState("এই ক্যাটাগরিতে কোনো কাজ নেই।")
    }

    // ==================== 4. POMODORO FOCUS TIMER ====================
    private fun screenTimer() {
        sectionHeading("Pomodoro Focus Timer | পড়ার সময়")

        // Preset Mode Chips
        val presets = listOf(
            "25m Focus" to 25,
            "50m Deep" to 50,
            "5m Break" to 5,
            "15m Rest" to 15
        )
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presets.forEach { (label, mins) ->
            val active = currentModeMinutes == mins
            presetRow.addView(Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 11f
                setTextColor(if (active) Color.WHITE else textPrimary)
                background = GradientDrawable().apply {
                    setColor(if (active) primaryColor else cardColor)
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), borderColor)
                }
                val lp = LinearLayout.LayoutParams(0, dp(36), 1f); lp.setMargins(0, 0, dp(4), dp(12)); layoutParams = lp
                setOnClickListener {
                    timer?.cancel()
                    isTimerRunning = false
                    currentModeMinutes = mins
                    remainingMs = mins * 60 * 1000L
                    showScreen()
                }
            })
        }
        content.addView(presetRow)

        // Timer Circle Card
        val timerCard = createCard(24).apply { gravity = Gravity.CENTER }
        timerStatusLabel = TextView(this).apply {
            text = if (currentModeMinutes >= 25) "🎯 FOCUS SESSION (${currentModeMinutes} MIN)" else "☕ BREAK TIME (${currentModeMinutes} MIN)"
            textSize = 13f
            setTextColor(primaryColor)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        timerCard.addView(timerStatusLabel)

        timerLabel = TextView(this).apply {
            text = formatTime(remainingMs)
            textSize = 54f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(18))
        }
        timerCard.addView(timerLabel)

        startPauseBtn = styledButton(if (isTimerRunning) "⏸ Pause Timer" else "▶ Start Focus", accentGreen) {
            if (isTimerRunning) {
                timer?.cancel()
                isTimerRunning = false
                startPauseBtn?.text = "▶ Resume Focus"
            } else {
                startCountdown()
            }
        }
        timerCard.addView(startPauseBtn)

        timerCard.addView(styledButton("🔄 Reset Timer", textSecondary) {
            timer?.cancel()
            isTimerRunning = false
            remainingMs = currentModeMinutes * 60 * 1000L
            timerLabel?.text = formatTime(remainingMs)
            startPauseBtn?.text = "▶ Start Focus"
        })
        content.addView(timerCard)

        val statsCard = createCard(14)
        statsCard.addView(TextView(this).apply {
            text = "📊 Completed Sessions: ${prefs.getInt("sessions", 0)}   •   Total Focus: ${prefs.getInt("total_focus_minutes", 0)} mins"
            textSize = 13f
            setTextColor(textPrimary)
            gravity = Gravity.CENTER
        })
        content.addView(statsCard)
    }

    private fun startCountdown() {
        if (remainingMs <= 0) remainingMs = currentModeMinutes * 60 * 1000L
        isTimerRunning = true
        startPauseBtn?.text = "⏸ Pause Timer"
        timer?.cancel()
        timer = object : CountDownTimer(remainingMs, 1000) {
            override fun onTick(ms: Long) {
                remainingMs = ms
                timerLabel?.text = formatTime(ms)
            }

            override fun onFinish() {
                isTimerRunning = false
                remainingMs = 0
                timerLabel?.text = "00:00"
                startPauseBtn?.text = "▶ Start Again"
                if (currentModeMinutes >= 25) {
                    val prevSessions = prefs.getInt("sessions", 0) + 1
                    val prevMins = prefs.getInt("total_focus_minutes", 0) + currentModeMinutes
                    prefs.edit().putInt("sessions", prevSessions).putInt("total_focus_minutes", prevMins).apply()
                }
                notify("Study Timer Complete!", "চমৎকার! আপনার ${currentModeMinutes} মিনিটের সেশন সম্পন্ন হয়েছে।")
                toast("Session Complete!")
            }
        }.start()
    }

    // ==================== 5. SUBJECTS & SYLLABUS TRACKER ====================
    private fun screenSubjects() {
        sectionHeading("Subjects & Syllabus | বিষয় ও সিলেবাস")
        val formCard = createCard()
        val nameInput = styledInput("Subject Name (e.g. Chemistry 1st Paper)")
        val totalInput = styledInput("Total Chapters (e.g. 5)").apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        val doneInput = styledInput("Completed Chapters (e.g. 2)").apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        formCard.addView(nameInput)
        formCard.addView(totalInput)
        formCard.addView(doneInput)
        formCard.addView(styledButton("＋ Add Subject") {
            val name = nameInput.text.toString().trim()
            val total = totalInput.text.toString().toIntOrNull() ?: 0
            val done = (doneInput.text.toString().toIntOrNull() ?: 0).coerceAtMost(total)
            if (name.isBlank() || total <= 0) {
                toast("বিষয়ের নাম ও মোট অধ্যায় লিখুন")
                return@styledButton
            }
            val arr = loadList("subjects")
            arr.put(JSONObject().put("name", name).put("total", total).put("done", done))
            saveList("subjects", arr)
            toast("Subject added!")
            showScreen()
        })
        content.addView(formCard)

        val arr = loadList("subjects")
        if (arr.length() == 0) emptyState("এখনো কোনো বিষয় যোগ করা হয়নি।")
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val total = o.optInt("total", 1).coerceAtLeast(1)
            val done = o.optInt("done", 0).coerceIn(0, total)
            val pct = (done * 100) / total

            val card = createCard(14)
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(TextView(this).apply {
                text = "📘 ${o.optString("name")}"
                textSize = 16f
                setTextColor(textPrimary)
                setTypeface(null, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(badge("$pct%", if (pct == 100) accentGreen else primaryColor))
            card.addView(top)

            card.addView(TextView(this).apply {
                text = "Completed: $done / $total Chapters"
                textSize = 13f
                setTextColor(textSecondary)
                setPadding(0, dp(4), 0, dp(6))
            })

            card.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = pct
                progressTintList = ColorStateList.valueOf(if (pct == 100) accentGreen else primaryColor)
            })

            val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
            btnRow.addView(Button(this).apply {
                text = "+1 Chapter"
                isAllCaps = false
                textSize = 12f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply { setColor(accentGreen); cornerRadius = dp(8).toFloat() }
                val lp = LinearLayout.LayoutParams(0, dp(36), 1f); lp.marginEnd = dp(6); layoutParams = lp
                setOnClickListener {
                    if (done < total) {
                        o.put("done", done + 1)
                        saveList("subjects", arr)
                        showScreen()
                    }
                }
            })
            btnRow.addView(Button(this).apply {
                text = "Delete"
                isAllCaps = false
                textSize = 12f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply { setColor(accentRed); cornerRadius = dp(8).toFloat() }
                val lp = LinearLayout.LayoutParams(0, dp(36), 1f); lp.marginStart = dp(6); layoutParams = lp
                setOnClickListener { removeIndex("subjects", i); showScreen() }
            })
            card.addView(btnRow)
            content.addView(card)
        }
    }

    // ==================== 6. EXAM COUNTDOWN ====================
    private fun screenExams() {
        sectionHeading("Exam Countdown | পরীক্ষার কাউন্টডাউন")
        val formCard = createCard()
        val titleInput = styledInput("Exam Name (e.g. HSC Chemistry Model Test)")
        var selectedDateMs = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(7)
        val dateBtn = Button(this).apply {
            text = "📅 Select Exam Date: " + SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(selectedDateMs))
            isAllCaps = false
            setTextColor(textPrimary)
            background = GradientDrawable().apply { setColor(inputBgColor); cornerRadius = dp(10).toFloat() }
            val lp = LinearLayout.LayoutParams(-1, dp(44)); lp.setMargins(0, 0, 0, dp(8)); layoutParams = lp
            setOnClickListener {
                val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMs }
                DatePickerDialog(this@MainActivity, { _, y, m, d ->
                    cal.set(y, m, d, 9, 0, 0)
                    selectedDateMs = cal.timeInMillis
                    text = "📅 Exam Date: " + SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(selectedDateMs))
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            }
        }
        formCard.addView(titleInput)
        formCard.addView(dateBtn)
        formCard.addView(styledButton("＋ Add Exam") {
            if (titleInput.text.isBlank()) { toast("পরীক্ষার নাম লিখুন"); return@styledButton }
            val arr = loadList("exams")
            arr.put(JSONObject().put("name", titleInput.text.toString().trim()).put("dateMs", selectedDateMs))
            saveList("exams", arr)
            toast("Exam added!")
            showScreen()
        })
        content.addView(formCard)

        val arr = loadList("exams")
        if (arr.length() == 0) emptyState("কোনো পরীক্ষার তারিখ যোগ করা হয়নি।")
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val targetMs = o.optLong("dateMs")
            val diffDays = TimeUnit.MILLISECONDS.toDays(targetMs - System.currentTimeMillis())
            val card = createCard(14)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(this).apply {
                text = "🎯 ${o.optString("name")}"
                textSize = 16f
                setTextColor(textPrimary)
                setTypeface(null, Typeface.BOLD)
            })
            info.addView(TextView(this).apply {
                text = "Date: " + SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(targetMs))
                textSize = 13f
                setTextColor(textSecondary)
                setPadding(0, dp(3), 0, 0)
            })
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))

            val daysLabel = when {
                diffDays > 0 -> "$diffDays Days Left"
                diffDays == 0L -> "Today!"
                else -> "Completed"
            }
            val badgeCol = when {
                diffDays in 0..7 -> accentRed
                diffDays > 7 -> primaryColor
                else -> textSecondary
            }
            row.addView(badge(daysLabel, badgeCol))
            row.addView(TextView(this).apply {
                text = "  🗑️"
                textSize = 18f
                setOnClickListener { removeIndex("exams", i); showScreen() }
            })
            card.addView(row)
            content.addView(card)
        }
    }

    // ==================== 7. FLASHCARDS ====================
    private fun screenFlashcards() {
        sectionHeading("Study Flashcards | কুইক রিভিশন")
        val arr = loadList("flashcards")

        if (arr.length() > 0) {
            if (flashcardIndex >= arr.length()) flashcardIndex = 0
            val current = arr.getJSONObject(flashcardIndex)
            val cardBox = createCard(22).apply {
                gravity = Gravity.CENTER
                setOnClickListener {
                    flashcardFlipped = !flashcardFlipped
                    showScreen()
                }
            }
            cardBox.addView(TextView(this).apply {
                text = if (flashcardFlipped) "💡 ANSWER (ট্যাপ করে প্রশ্ন দেখুন)" else "❓ QUESTION ${flashcardIndex + 1}/${arr.length()} (ট্যাপ করে উত্তর দেখুন)"
                textSize = 12f
                setTextColor(if (flashcardFlipped) accentGreen else primaryColor)
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
            })
            cardBox.addView(TextView(this).apply {
                text = if (flashcardFlipped) current.optString("a") else current.optString("q")
                textSize = 19f
                setTextColor(textPrimary)
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, dp(24), 0, dp(24))
            })
            val navRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            navRow.addView(Button(this).apply {
                text = "◀ Prev"
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply { setColor(primaryColor); cornerRadius = dp(8).toFloat() }
                val lp = LinearLayout.LayoutParams(0, dp(38), 1f); lp.marginEnd = dp(6); layoutParams = lp
                setOnClickListener {
                    flashcardIndex = if (flashcardIndex - 1 < 0) arr.length() - 1 else flashcardIndex - 1
                    flashcardFlipped = false
                    showScreen()
                }
            })
            navRow.addView(Button(this).apply {
                text = "Next ▶"
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply { setColor(primaryColor); cornerRadius = dp(8).toFloat() }
                val lp = LinearLayout.LayoutParams(0, dp(38), 1f); lp.marginStart = dp(6); layoutParams = lp
                setOnClickListener {
                    flashcardIndex = (flashcardIndex + 1) % arr.length()
                    flashcardFlipped = false
                    showScreen()
                }
            })
            cardBox.addView(navRow)
            content.addView(cardBox)
        }

        val addCard = createCard()
        addCard.addView(TextView(this).apply {
            text = "Create New Flashcard"
            textSize = 15f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        })
        val qInput = styledInput("Question / Formula (e.g. pH এর সংজ্ঞা কী?)")
        val aInput = styledInput("Answer (e.g. হাইড্রোজেন আয়নের ঋণাত্মক লগারিদম)")
        addCard.addView(qInput)
        addCard.addView(aInput)
        addCard.addView(styledButton("＋ Save Flashcard", accentPurple) {
            if (qInput.text.isBlank() || aInput.text.isBlank()) { toast("প্রশ্ন ও উত্তর লিখুন"); return@styledButton }
            arr.put(JSONObject().put("q", qInput.text.toString().trim()).put("a", aInput.text.toString().trim()))
            saveList("flashcards", arr)
            flashcardIndex = arr.length() - 1
            flashcardFlipped = false
            toast("Flashcard saved!")
            showScreen()
        })
        content.addView(addCard)
    }

    // ==================== 8. MULTI-NOTE ORGANIZER ====================
    private fun screenNotes() {
        sectionHeading("Study Notes | স্টাডি নোটস")
        val formCard = createCard()
        val noteTitle = styledInput("Note Title (e.g. এসিড-ক্ষার সমতা নোট)")
        val noteBody = styledInput("Write your key points here...", singleLine = false).apply {
            minLines = 4
            gravity = Gravity.TOP
        }
        formCard.addView(noteTitle)
        formCard.addView(noteBody)
        formCard.addView(styledButton("💾 Save Note") {
            if (noteTitle.text.isBlank() || noteBody.text.isBlank()) { toast("শিরোনাম ও নোট লিখুন"); return@styledButton }
            val arr = loadList("notes_list")
            val timeStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
            arr.put(JSONObject().put("title", noteTitle.text.toString().trim()).put("body", noteBody.text.toString().trim()).put("time", timeStr))
            saveList("notes_list", arr)
            toast("Note saved!")
            showScreen()
        })
        content.addView(formCard)

        val arr = loadList("notes_list")
        if (arr.length() == 0) emptyState("কোনো নোট সেভ করা নেই।")
        for (i in arr.length() - 1 downTo 0) {
            val o = arr.optJSONObject(i) ?: continue
            val card = createCard(14)
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(TextView(this).apply {
                text = "📝 ${o.optString("title")}"
                textSize = 16f
                setTextColor(primaryColor)
                setTypeface(null, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(TextView(this).apply {
                text = "🗑️"
                textSize = 18f
                setOnClickListener { removeIndex("notes_list", i); showScreen() }
            })
            card.addView(top)
            card.addView(TextView(this).apply {
                text = o.optString("time")
                textSize = 11f
                setTextColor(textSecondary)
                setPadding(0, dp(2), 0, dp(6))
            })
            card.addView(TextView(this).apply {
                text = o.optString("body")
                textSize = 14f
                setTextColor(textPrimary)
            })
            content.addView(card)
        }
    }

    // ==================== 9. PROGRESS & ANALYTICS ====================
    private fun screenProgress() {
        sectionHeading("Progress & Analytics | অগ্রগতি")
        val tasks = loadList("tasks")
        var done = 0
        for (i in 0 until tasks.length()) if (tasks.optJSONObject(i)?.optBoolean("done") == true) done++
        val total = tasks.length()
        val pct = if (total == 0) 0 else (done * 100) / total

        val card1 = createCard(16)
        card1.addView(TextView(this).apply {
            text = "✅ Task Completion Rate: $pct% ($done / $total)"
            textSize = 16f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
        })
        card1.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = pct
            progressTintList = ColorStateList.valueOf(accentGreen)
            setPadding(0, dp(8), 0, dp(8))
        })
        card1.addView(TextView(this).apply {
            text = "🔥 Current Study Streak: ${prefs.getInt("study_streak", 1)} Days\n" +
                   "⏱️ Completed Pomodoro Sessions: ${prefs.getInt("sessions", 0)}\n" +
                   "🕒 Total Focus Time: ${prefs.getInt("total_focus_minutes", 0)} Minutes\n" +
                   "📚 Active Subjects: ${loadList("subjects").length()}\n" +
                   "📝 Saved Notes: ${loadList("notes_list").length()}"
            textSize = 14f
            setTextColor(textSecondary)
            setLineSpacing(dp(4).toFloat(), 1f)
        })
        content.addView(card1)
    }

    // ==================== 10. BACKUP & RESTORE ====================
    private fun screenBackup() {
        sectionHeading("Backup & Restore | ব্যাকআপ")
        val card = createCard(16)
        card.addView(TextView(this).apply {
            text = "আপনার সব রুটিন, টাস্ক, নোটস এবং সাবজেক্টের ডেটা JSON ফরম্যাটে কপি করে নিরাপদে রাখতে পারেন।"
            textSize = 14f
            setTextColor(textSecondary)
            setPadding(0, 0, 0, dp(12))
        })
        card.addView(styledButton("📋 Copy Full Backup to Clipboard", primaryColor) {
            val backup = JSONObject()
                .put("routines", loadList("routines"))
                .put("tasks", loadList("tasks"))
                .put("subjects", loadList("subjects"))
                .put("exams", loadList("exams"))
                .put("flashcards", loadList("flashcards"))
                .put("notes_list", loadList("notes_list"))
            val cb = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("StudyPlannerBackup", backup.toString()))
            toast("Backup JSON copied to clipboard!")
        })

        val restoreInput = styledInput("Paste Backup JSON here to restore...", singleLine = false).apply { minLines = 3 }
        card.addView(restoreInput)
        card.addView(styledButton("♻️ Restore Data from JSON", accentGreen) {
            try {
                val obj = JSONObject(restoreInput.text.toString())
                if (obj.has("routines")) saveList("routines", obj.getJSONArray("routines"))
                if (obj.has("tasks")) saveList("tasks", obj.getJSONArray("tasks"))
                if (obj.has("subjects")) saveList("subjects", obj.getJSONArray("subjects"))
                if (obj.has("exams")) saveList("exams", obj.getJSONArray("exams"))
                if (obj.has("flashcards")) saveList("flashcards", obj.getJSONArray("flashcards"))
                if (obj.has("notes_list")) saveList("notes_list", obj.getJSONArray("notes_list"))
                toast("Data restored successfully!")
                showScreen()
            } catch (_: Exception) {
                toast("Invalid Backup JSON!")
            }
        })
        content.addView(card)
    }

    // ==================== 11. SETTINGS & ABOUT ====================
    private fun screenSettings() {
        sectionHeading("Settings | সেটিংস")
        val card = createCard(16)
        card.addView(TextView(this).apply {
            text = "Daily Study Goal (Minutes)"
            textSize = 15f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(6))
        })
        val goalInput = styledInput("e.g. 120").apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(prefs.getInt("daily_goal_minutes", 120).toString())
        }
        card.addView(goalInput)
        card.addView(styledButton("Save Goal") {
            val g = goalInput.text.toString().toIntOrNull() ?: 120
            prefs.edit().putInt("daily_goal_minutes", g.coerceAtLeast(10)).apply()
            toast("Daily goal updated!")
        })
        card.addView(styledButton(if (isDark) "☀️ Switch to Light Mode" else "🌙 Switch to Dark Mode", accentPurple) {
            isDark = !isDark
            prefs.edit().putBoolean("dark_mode", isDark).apply()
            showScreen()
        })
        content.addView(card)
    }

    private fun screenAbout() {
        sectionHeading("About | অ্যাপ সম্পর্কে")
        val card = createCard(18)
        card.addView(TextView(this).apply {
            text = "Study Planner v2.0 (Pro Edition)\n\n" +
                   "Developed by: Sajib Ahmed\n" +
                   "Language: Bilingual (Bangla & English)\n\n" +
                   "Features Included:\n" +
                   "• Top Toolbar with Back Navigation, Search, Dark Mode & 3-Dot Menu\n" +
                   "• Pomodoro & Deep Work Timer\n" +
                   "• Weekly Study Routine & Smart Task Manager\n" +
                   "• Subject & Syllabus Progress Tracker\n" +
                   "• Exam Countdown & Flashcards\n" +
                   "• Multi-Note Organizer & JSON Backup"
            textSize = 14f
            setTextColor(textPrimary)
            setLineSpacing(dp(4).toFloat(), 1f)
        })
        content.addView(card)
    }

    // ==================== GLOBAL SEARCH DIALOG ====================
    private fun showGlobalSearchDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }
        val queryInput = EditText(this).apply {
            hint = "Search tasks, notes, routines, subjects..."
            setSingleLine(true)
        }
        val resultsView = TextView(this).apply {
            text = "Type a keyword above to search across your planner."
            textSize = 13f
            setPadding(0, dp(10), 0, dp(6))
        }
        queryInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s.toString().trim().lowercase(Locale.getDefault())
                if (q.isEmpty()) {
                    resultsView.text = "Type a keyword above to search."
                    return
                }
                val sb = StringBuilder()
                val tasks = loadList("tasks")
                for (i in 0 until tasks.length()) {
                    val t = tasks.optJSONObject(i)?.optString("name") ?: ""
                    if (t.lowercase(Locale.getDefault()).contains(q)) sb.append("✅ Task: $t\n")
                }
                val notes = loadList("notes_list")
                for (i in 0 until notes.length()) {
                    val n = notes.optJSONObject(i) ?: continue
                    if (n.optString("title").lowercase(Locale.getDefault()).contains(q) ||
                        n.optString("body").lowercase(Locale.getDefault()).contains(q)) {
                        sb.append("📝 Note: ${n.optString("title")}\n")
                    }
                }
                val routines = loadList("routines")
                for (i in 0 until routines.length()) {
                    val r = routines.optJSONObject(i) ?: continue
                    if (r.optString("subject").lowercase(Locale.getDefault()).contains(q)) {
                        sb.append("📅 Routine: ${r.optString("subject")} (${r.optString("day")})\n")
                    }
                }
                resultsView.text = if (sb.isEmpty()) "No matching results found." else sb.toString()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        box.addView(queryInput)
        box.addView(resultsView)

        AlertDialog.Builder(this)
            .setTitle("🔍 Global Search")
            .setView(box)
            .setPositiveButton("Close", null)
            .show()
    }

    // ==================== REMINDER & HELPERS ====================
    private fun reminderDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(4))
        }
        val input = EditText(this).apply { hint = "Reminder message (e.g. রসায়ন পড়তে বসো)"; setSingleLine(true) }
        val minsInput = EditText(this).apply {
            hint = "Minutes from now (e.g. 30)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText("30")
        }
        box.addView(input)
        box.addView(minsInput)
        AlertDialog.Builder(this)
            .setTitle("⏰ Set Study Reminder")
            .setView(box)
            .setPositiveButton("Set Reminder") { _, _ ->
                val mins = (minsInput.text.toString().toIntOrNull() ?: 30).coerceAtLeast(1)
                scheduleReminder(input.text.toString(), mins)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun scheduleReminder(message: String, minutes: Int) {
        val intent = Intent(this, ReminderReceiver::class.java)
            .putExtra("message", message.ifBlank { "পড়ার সময় হয়েছে! Time to study!" })
        val pi = PendingIntent.getBroadcast(
            this,
            (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = getSystemService(ALARM_SERVICE) as AlarmManager
        alarm.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60_000L, pi)
        toast("Reminder set for $minutes minutes later!")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("study_reminders", "Study reminders", NotificationManager.IMPORTANCE_HIGH)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun notify(title: String, message: String) {
        val n = NotificationCompat.Builder(this, "study_reminders")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(1, n)
    }

    private fun emptyState(msg: String) {
        content.addView(TextView(this).apply {
            text = msg
            textSize = 14f
            setTextColor(textSecondary)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(24), dp(16), dp(24))
        })
    }

    private fun loadList(key: String): JSONArray =
        try { JSONArray(prefs.getString(key, "[]")) } catch (_: Exception) { JSONArray() }

    private fun saveList(key: String, arr: JSONArray) {
        prefs.edit().putString(key, arr.toString()).apply()
    }

    private fun removeIndex(key: String, index: Int) {
        val arr = loadList(key)
        val updated = JSONArray()
        for (j in 0 until arr.length()) if (j != index) updated.put(arr.get(j))
        saveList(key, updated)
    }

    private fun formatTime(ms: Long): String {
        val seconds = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val channelId = "study_reminders"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Study reminders", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val n = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Study Planner • Sajib Ahmed")
            .setContentText(intent.getStringExtra("message") ?: "Time to study!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
    }
}
