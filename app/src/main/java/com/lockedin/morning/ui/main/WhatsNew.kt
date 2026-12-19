package com.lockedin.morning.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lockedin.morning.App
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.Pic
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.windowInsetsTopHeight

/**
 * The popup after an update. Add a [Note] for every release that users should hear about.
 * Builds with no note (small fixes) show nothing.
 */
object WhatsNew {
    data class Item(val emoji: String, val title: String, val text: String)
    /** [tour] = also show the whole list of features, because many things moved. */
    data class Note(val build: Int, val items: List<Item>, val tour: Boolean = false)
    data class Section(val title: String, val items: List<Item>)

    /** Newest first. */
    val NOTES = listOf(
        Note(94, listOf(
            Item("📝", "Mistake notebook", "On an exam page, tap Mistake notebook. Log each question you got wrong and why: careless, a gap, misread, too slow or wrong method. A chart shows your most common reason and gives one tip. Tap Make a card to turn a mistake into a flashcard. After a past paper, tap Log mistakes."),
        )),
        Note(93, listOf(
            Item("🕒", "When urges hit", "The weekly report now draws a 24-hour clock showing when you open the mindful gate most often, with a practical tip for your peak hour."),
        )),
        Note(92, listOf(
            Item("📌", "Cheat sheet", "On an exam page, tap Cheat sheet. Pin formulas, key facts, dates and reminders, filter by type, and export a 2-column A4 PDF to glance at before the exam."),
        )),
        Note(91, listOf(
            Item("✅", "Exam readiness", "Each exam page now starts with Exam readiness: one 0–100 score built from chapters, re-reads, card memory, recall checks and exam-day prep, with one tap to fix the weakest part."),
        )),
        Note(90, listOf(
            Item("🎯", "Grade goal", "On an exam page, tap Grade goal. Enter your coursework marks and weights, pick your target grade, and see the exact mark you need on the final. Includes a live what-if slider."),
            Item("🛠️", "Small fixes", "Fixed the year picture scaling with 10 active days, stopped common words like \"into\" from counting as keywords in Explain it back, and made clock formatting wrap negative times."),
        )),
        Note(89, listOf(
            Item("💡", "Teach it back", "Study → Teach it back, or on an exam page. Explain any topic as if to a 12-year-old. The app checks for hard words, long sentences, examples and missed cards, asks 3 beginner questions, then scores your simpler second draft."),
        )),
        Note(88, listOf(
            Item("📤", "Share your study timeline", "In Study → Exam season → Share, or Week plan, make a picture of your exams and your next 7 days to send to a friend. Choose which exams and whether to show your progress, or copy it as text."),
        )),
        Note(87, listOf(
            Item("🔁", "Re-read plan", "On an exam page, tap Re-read plan. Finished chapters come back after 1, 3, 7, 14 and 30 days, or the day before the exam. Today tells you when chapters are due."),
        )),
        Note(86, listOf(
            Item("🌅", "Exam morning", "On an exam page, tap Exam morning. Say when the exam starts and how long the trip takes. The app works back and tells you when to wake up, eat, review and leave. Tap Set alarm to put the wake-up time in your clock app. The day before an exam, Today asks you to plan it."),
        )),
        Note(85, listOf(
            Item("🧘", "Calm", "Study → Calm, or You → Calm. Pick a breathing pattern and a length, and follow the circle. Each day, tell the app how you feel about your exams. The answer stays on your phone. A graph shows the last 14 days."),
        )),
        Note(84, listOf(
            Item("⏱️", "Past paper", "On an exam page, tap Past paper. Set the time and the marks, and write a real paper on paper. The phone shows the time left and the mark that you should be at. When you finish, type your score to see how you do over time."),
        )),
        Note(83, listOf(
            Item("🗓️", "Week plan", "Study → Coming up → Week. You see your next 7 days: classes and study blocks for each exam. Tap Add to your calendar to send the blocks to your calendar app."),
        )),
        Note(82, listOf(
            Item("🎒", "Exam-day kit", "An exam page has Exam-day kit. Tick what you pack: pens, calculator, ID. Add your own items. Today reminds you the day before."),
        )),
        Note(81, listOf(
            Item("✏️", "Blurt", "An exam page has Blurt. Write all you know in 5 minutes, without notes. The app shows which cards your text holds, and you review the rest."),
        )),
        Note(80, listOf(
            Item("⚡", "Cram the night before", "The day before an exam, Today offers Cram. You go through up to 40 cards of the exam, the weakest first. A missed card comes back until you know it."),
            Item("🎓", "Exam countdown on the widget", "The sky widget shows your next exam when it is 2 weeks away or less."),
        )),
        Note(79, listOf(
            Item("📅", "Exam season", "With 2 or more exams, Study shows them on one time line. You see which exams are close together."),
            Item("🗓️", "Add to your calendar", "An exam page puts the exam day in your calendar app."),
        )),
        Note(78, listOf(
            Item("🌙", "Cards before sleep", "In the first hour of the night lock, the lock screen offers 5 cards. Sleep helps you keep what you learned last."),
        )),
        Note(77, listOf(
            Item("📈", "Exam results", "Add your mark after an exam. You → Exam results shows your marks next to your hours of study, and if more study gave better marks."),
        )),
        Note(76, listOf(
            Item("🎧", "Say the answer", "With Type the answer on, tap the microphone and say it. Good for words in another language."),
            Item("🤝", "Share your cards", "Send cards to a friend as a list. They paste it into Write a new card → A list. All cards → Share, or Share on a set of cards."),
        )),
        Note(75, listOf(
            Item("📝", "Paste a list", "Write a new card → A list. Paste one card on each line, like \"der Hund - the dog\". All become cards at once."),
            Item("🔁", "Ask both ways", "For words in another language: a second card asks from the answer to the question."),
            Item("📅", "Your study days", "An exam page shows a square for each day to the exam. Green squares are days that you studied for it."),
        )),
        Note(74, listOf(
            Item("🃏", "All cards", "See every card in one list, with how sure you are to know it now. Search, change, pause or delete. Study → All cards."),
            Item("✏️", "Write your own cards", "Write a question and an answer. Or paste a sentence and tap the words to hide: each word makes a gap card."),
        )),
        Note(73, listOf(
            Item("✏️", "Type the answer", "Type the answer of a flashcard, then check it. Small typing errors are fine. Settings → Review → Type the answer."),
            Item("🃏", "Pocket cards", "One card in a notification every few hours. Show the answer and rate it there. Settings → Reminders → Pocket cards."),
            Item("📄", "Revision sheet", "An exam page makes a PDF of all its cards. Print it, fold it on the line and test yourself on paper."),
        )),
        Note(72, listOf(
            Item("🎓", "After an exam", "Today asks how it went. Write one thing to do differently. You see it when you add your next exam."),
            Item("🗓️", "The road to your exam", "An exam page shows the way from today to the exam day: chapters done, chapters left and the days for review."),
            Item("📊", "New report", "The weekly report shows a sun for each day. Long rays mean much learning."),
            Item("🎨", "New pages", "Practice test, Read aloud and Learn by heart have new pictures that show how they work."),
        )),
        Note(71, listOf(
            Item("🎓", "Exam warm-up", "On the day of an exam, Today asks you to warm up. You see up to 10 cards of the exam, the hardest first. Then put the phone away."),
        )),
        Note(70, listOf(
            Item("🌅", "Sky widget", "Your home screen shows the sky of this hour. Your classes and study blocks are on the sun's way. Settings → Appearance → Add sky widget."),
            Item("🧠", "Hard cards", "If you forget a card 3 times, more reviews do not help much. Change it, split it or add a memory hook. Study → Hard cards."),
            Item("📊", "Coming back", "Bars show how many cards come back on each of the next 14 days. Study → Memory."),
        )),
        Note(69, listOf(
            Item("🌅", "A new look", "The whole app has a new design. Today starts with the sky of this hour. The sun goes over your day, and your classes and study blocks are on its way."),
            Item("🎓", "A Study tab", "Cards, the timer, exams, homework, the timetable and all ways to learn are now in one place."),
            Item("📝", "Homework", "Type what it is, when it is due and how long it takes. The app divides the work over the days before. Study → Coming up → Add."),
            Item("⏰", "Best hours", "See at which hours you remember most. The plan puts exams and homework there. Study → Best hours."),
            Item("🗣️", "Explain it back", "Explain a topic in your own words, with no notes. You see the points that you left out. Study → Explain it back."),
            Item("🔎", "Find a setting", "Settings has a search field. Type a word, for example alarm."),
        ), tour = true),
        Note(68, listOf(
            Item("🎧", "Read aloud", "Your phone reads your cards to you: the question, time to think, then the answer. It works with the screen off and with the buttons on your headphones. Study → Read aloud."),
            Item("🗓️", "Timetable", "Type your classes. Each day, the app plans your study around them, from your exams, your goals and the classes of the day. Study → Timetable."),
            Item("🔕", "Focus in class", "If you want it, distracting apps stay closed during your classes. You find the switch on the Timetable page."),
            Item("☀️", "Your year in a picture", "Each day is a ray of light, and busy days are long. Choose a style and share it. You → Your year in one picture."),
        )),
        Note(67, listOf(
            Item("📝", "Practice test", "Take a test from your own cards, with a time limit and a score. You see your weak chapters, and your mistakes go to Review. Study → Practice test, or an exam."),
            Item("🧠", "Learn by heart", "A verse, a poem or a definition. Words go away step by step, until you say it all. The app checks your words. Study → Learn by heart."),
            Item("☕", "Study breaks", "Choose 15 + 3, 25 + 5 or 50 + 10. The timer stops for your break and starts again by itself. Study → Set the timer → Breaks."),
            Item("🌧️", "Study sounds", "Rain, waves or noise while the timer runs. They work with no internet. In silent study, use headphones."),
            Item("🎯", "Goals for each subject", "Set minutes a week for a subject. You see how much a day is left. Study → Set the timer → This week by subject."),
        )),
        Note(66, listOf(
            Item("⚡", "Instant invites", "When a friend asks you to study, the notice comes at once, also when your screen is off. The same is true for group rooms and answers."),
            Item("👏", "Faster cheers and challenges", "Cheers, partner alerts and morning challenges arrive in seconds, not once an hour."),
            Item("🌙", "Quiet at night", "From 22:00 to 07:00, a phone that is not in use stays quiet. You see the news later."),
            Item("🔐", "Privacy", "The notices go through Google with one word and no names. This is on only with Friends. Settings → Privacy has the details."),
        )),
        Note(65, listOf(
            Item("👥", "Study with a group", "Start a room for your study group. Up to 8 people study at the same time, and you see everyone's timer. Study → Set the timer → With others."),
            Item("📅", "Study with a friend each week", "Choose the days and the time. Both phones ask you to study, and you build a streak together."),
            Item("🔥", "A shared streak", "A planned day counts when both of you studied. It does not have to be at the same time. Other days do not break the streak."),
        )),
        Note(64, listOf(
            Item("🎓", "Exam countdown", "Type the day of your exam and the chapters. The app tells you what to study each day. If you miss a day, it divides the rest again. Study → Coming up → Add."),
            Item("🧠", "Fresh on exam day", "The cards of your exam come back once more in the last days, so nothing waits until it is too late."),
            Item("📷", "Cards from a book page", "Photograph a page of your textbook. Your phone reads the text, and you get flashcards. Learn → Make cards from a book page."),
            Item("📱", "Study widget", "See today's minutes on your home screen. Tap Start, and the next session begins. Hold the home screen → Widgets → Locked In."),
        )),
        Note(63, listOf(
            Item("👥", "Study with a friend", "Choose a friend and how long. When they say yes, both timers start, and you see each other's timer. Study → Set the timer → Study with a friend."),
            Item("👀", "You see when they stop", "If your friend leaves early, you get a notice. If you leave early, they get one."),
            Item("🔔", "Invites", "An invite comes as a notice when your friend uses their phone. It ends after 15 minutes. Settings → Study turns this off."),
        )),
        Note(60, listOf(
            Item("🃏", "What did you learn?", "After study, write 1 to 3 things that you remember. They become flashcards, and they come back in Review. You can also do it later: Study → Set the timer → Last sessions."),
            Item("📖", "Bible reading plans", "Choose John, Proverbs, the whole Bible or any other book. Each study session shows the next chapters. Study → Reading plans."),
            Item("📘", "Plans for any book", "Type the name and the pages of your textbook. Choose how many pages you read each time."),
            Item("🕊️", "No lost days", "If you miss a day, the plan waits for you. After a session, you can correct how far you read."),
        )),
        Note(59, listOf(
            Item("📖", "Study mode", "Put your phone away and study the Bible, a textbook or anything else. The phone is locked until your time is done. Study → Set the timer."),
            Item("🤫", "Silent study", "The timer runs only while the room is quiet. When people talk it stops, and it runs again after 5 seconds of quiet."),
            Item("⏱️", "Plain timer", "Do you read out loud, or is your place loud? Use the timer that you pause yourself."),
            Item("📅", "Study every day", "Choose the minutes, the time and the days. At that time, the phone asks you to study. Settings → Study."),
            Item("🔐", "Nothing is recorded", "Silent study needs the microphone. Your phone checks the sound itself. It does not save it, send it or understand words."),
        )),
        Note(57, listOf(
            Item("☀️", "Morning lock", "Lock the whole phone for the first 20 minutes of your day. Calls, alarms and emergency numbers still work. It waits for your last alarm. Settings → Morning lock."),
            Item("🌙", "Night lock", "The phone locks at bedtime and opens when your last alarm rings. Calls, alarms and emergency numbers still work. Settings → Night lock."),
            Item("🚶", "Prove you are up", "End the morning lock early: walk 30 steps, or scan a barcode in your bathroom. Settings → Morning lock."),
            Item("🌅", "Morning routine", "Tick your habits on the morning lock. When all are done, the phone opens 5 minutes early."),
            Item("🤝", "Morning challenge", "You and a friend do the morning lock for 7 days, and see each other's days. Friends → tap a friend."),
            Item("📄", "Lessons from your notes", "Text, a web page or a PDF becomes a quiz and flashcards. Learn → Notes, or share it to Locked In."),
            Item("🔐", "Privacy", "Read the privacy policy and delete your server data in Settings → Privacy. If the app crashes, it asks before it sends a report."),
            Item("🌱", "Grow", "A new place to improve your days. Today → Grow. All of it is free. Only the coach chat needs an AI key or Pro."),
            Item("🎯", "One goal, one small step a day", "Type a goal. You get a step for each day. If a step is too hard, it gets smaller. Each week the plan changes to fit what worked."),
            Item("✅", "Habits", "Add small habits and tick them off on Today. Link each one to something you already do."),
            Item("🧪", "7-day experiments", "Try one change for a week, for example no phone in bed. The app compares your real numbers before and after."),
            Item("🌙", "Daily check-in", "Rate your mood, energy and sleep in 10 seconds. After 8 days, the app can show what goes with your better days."),
            Item("💬", "Coach", "Ask anything about your habits and goals. It knows your numbers. Type or talk."),
            Item("🌬️", "Breathe", "3 guided breathing patterns for stress, focus and sleep."),
            Item("💡", "Use it today", "Each day, one idea from your lessons to use in real life."),
        )),
        Note(56, listOf(
            Item("💳", "Buy Pro in the app", "Settings → Locked In Pro. Pick monthly, yearly or lifetime and pay on a secure Stripe page. Pro turns on by itself."),
            Item("🔑", "Your key by email", "After you pay, we email your key. One key works on up to 3 phones."),
            Item("📧", "Lost your key?", "On the Pro screen, tap \"Lost your key? Email it to me\"."),
            Item("🛡️", "Safer licence", "Pro now uses a signed licence. It works offline for up to 3 weeks."),
        )),
        Note(55, listOf(
            Item("⭐", "Locked In Pro", "Try it free for 7 days. Settings → Locked In Pro."),
            Item("🤖", "AI with no key", "With Pro, lessons, quizzes and paths work without your own AI key."),
            Item("☁️", "Cloud backup", "An encrypted backup every day. Restore it on a new phone with your key."),
            Item("🤝", "Accountability partner", "Tap a friend → Make accountability partner. They hear about it when you give up early."),
            Item("👥", "Study groups", "Friends → Groups. Join with a code. Pro makes new groups."),
            Item("📈", "Insights", "The You tab shows 6 months of trends with Pro."),
            Item("🗺️", "Saved paths", "With Pro, every path you start is kept, with your place in it."),
            Item("🎨", "Colours and widget", "4 new colours and a see-through widget with Pro."),
        )),
        Note(54, listOf(
            Item("📖", "Full guide in the app", "All features now has the whole guide: setup, the lesson, every focus tool, reminders and backup. Settings → Backup & about → All features."),
        )),
        Note(53, listOf(
            Item("🎉", "What's new", "After each update, this screen shows what changed. To see it again, open Settings → Backup & about."),
            Item("🧭", "Feature tour", "To see every feature, tap All features in Settings → Backup & about."),
        )),
        Note(51, listOf(
            Item("🟢", "Week dots on the widget", "The large widget shows the last 7 days. A sun is a good day."),
            Item("🌙", "One notice on Sunday", "On Sunday the weekly report comes, and the daily recap does not."),
        )),
        Note(50, listOf(
            Item("↩️", "Undo in Review", "Tapped the wrong rating? Tap Undo."),
            Item("🟢", "Week dots", "Today shows the last 7 days. A lesson or 10 reviews makes a good day."),
            Item("⏭️", "Skipped today", "If you leave the lesson without a pass, Today says so. Tap Do it now."),
        )),
        Note(49, listOf(
            Item("🔕", "Silence during focus", "Turn on Do Not Disturb during focus. Settings → Reminders."),
            Item("⏰", "Schedule heads-up", "A notice comes 15 minutes before a schedule starts."),
            Item("⏱️", "Gate minutes", "The gate shows your time in that app today."),
            Item("📤", "Share your week", "Send your weekly report as a short text."),
            Item("⚙️", "Fewer settings", "14 tiles instead of 18. Quiet hours are in Schedules. AI keys are in Daily lesson."),
        )),
    )

    val TOUR = listOf(
        Section("Start here", listOf(
            Item("🛡️", "Accessibility service", "Settings → Accessibility → Locked In → On. The lesson, the gate and focus do not work without it. It only checks which app is open. It never reads your messages."),
            Item("🔔", "Notifications", "Allow them for reminders and timers."),
            Item("🔋", "Run in the background", "Allow it, so that Android does not stop the app to save battery. Check all three in Settings → Permissions."),
            Item("🧭", "The tabs", "Today: the next thing to do, and your whole day. Study: cards, the timer, exams, homework and the timetable. Learn: videos and paths. Friends: friends and leagues. You: your level and your numbers. The gear on Today opens Settings."),
        )),
        Section("The daily lesson", listOf(
            Item("🔒", "Morning lesson", "In the morning, your phone locks to a short video and a quiz. Watch to the end. Get 70% right to unlock the phone."),
            Item("🔁", "If you fail", "The app shows what you missed. Then try again."),
            Item("✍️", "No quiz?", "If the app cannot write a quiz, write a summary of 40 words or more instead."),
            Item("☕", "Breaks", "You get 15 minutes of breaks per lesson. The lesson comes back when the timer ends."),
            Item("🆘", "Emergency exit", "Hold the exit button for 2 seconds. Calls and alarms always work. After a safety time limit, the phone unlocks by itself."),
            Item("⏭️", "Skipped today", "If you leave without a pass, Today says so. Tap Do it now. It still counts."),
            Item("🔎", "Pick your video", "In Learn, search a topic or paste a YouTube link. You can also share a video from the YouTube app to Locked In. Queued videos come first."),
            Item("🗺️", "Paths", "In Learn, type any topic, for example chess. With an AI key, you get a course. Each day's lesson is the next unit."),
            Item("🤖", "AI keys (optional)", "Settings → Daily lesson. A free Gemini key lets the app write notes, quizzes and flashcards, even for videos with no captions."),
            Item("📄", "From your notes", "Learn → Queue or Notes → Make a lesson from your notes. Paste text or a link, or pick a PDF. You can also share a page or a PDF from another app. You get key points, a quiz and flashcards. With no AI key, the quiz is simple."),
            Item("🎚️", "Lesson settings", "Settings → Daily lesson: video length, videos per lesson, quiz size, pass mark and your topics."),
        )),
        Section("Remember it", listOf(
            Item("🧠", "Review", "Each lesson makes flashcards. A card comes back just before you would forget it (FSRS-6). Rate each card."),
            Item("🎧", "Read aloud", "Study → Read aloud. Choose the cards, the time to think and the speed. You can rate a card with I knew it or Forgot. Cards without a rating stay in Review."),
            Item("📝", "Practice test", "Study → Practice test, or the same button on an exam. You need 4 cards or more. The score comes at the end, and the cards that you missed are due in Review."),
            Item("🗣️", "Explain it back", "Study → Explain it back. Choose a topic and explain it in your own words, with no notes. You see which points you left out, and their cards are due in Review. With an AI key or Pro, the AI compares the meaning. Without one, the app compares the words."),
            Item("💡", "Teach it back", "Study → Teach it back. Explain any topic simply, see hard words and missing examples, answer 3 student questions, then refine your draft to lift your clarity score."),
            Item("🧠", "Learn by heart", "Study → Learn by heart. Add your own text, or pick a Bible verse. At the end, say it or type it. At 90% it becomes a card in Review."),
            Item("↩️", "Undo", "Tapped the wrong rating? Tap Undo."),
            Item("🔥", "Streak", "Do a lesson or 10 reviews each day. Each 7 days in a row earns a freeze. A freeze saves your streak on a missed day."),
            Item("☀️", "The week", "The last 7 days, on Today and on the widget. A sun is a good day."),
            Item("⚡", "XP and quests", "Get XP for lessons, reviews, focus and back-outs. Do 3 small quests each day. Set your daily XP goal in Settings → Review."),
        )),
        Section("Grow: improve your days", listOf(
            Item("🎯", "Goal", "Today → Grow → Goal. Type what you want and why. Do one small step a day, then tap Done, Too hard or Not today. After a week, tap Plan next week. With an AI key or Pro, the AI writes the steps and can ask you questions first."),
            Item("✅", "Habits", "Tick them off on Today. Pick the days. Add a cue: \"After I make coffee\". Tap a habit in Grow to change or remove it."),
            Item("🌙", "Check-in", "Mood, energy, sleep and one good thing. If you use Grow, the 9 pm recap reminds you. Your notes stay on your phone and in your backups. They are never sent to an AI."),
            Item("🧪", "Experiments", "Pick one change for 7 days. At the end you see before and after. Keep it as a habit with one tap."),
            Item("🔍", "What helps you", "After 8 check-ins: what goes with a better mood. It is a hint, not proof."),
            Item("💬", "Coach", "Shows tips from your numbers. With an AI key or Pro, you can also chat. Your app numbers, habits and goal go to that AI. Chats are not saved."),
            Item("🌬️", "Breathe", "Box, 4-7-8 or slow breathing for 2 minutes."),
            Item("💡", "Use it today", "One takeaway from your last lessons. Use it in real life for 10 XP."),
        )),
        Section("Less scrolling", listOf(
            Item("☀️", "Morning lock", "Settings → Morning lock. The whole phone is locked for the first 5–60 minutes after you get up. Calls, alarms and emergency numbers work. If another alarm is due within 2 hours, the lock waits for it. If you go back to sleep and a new alarm rings, it starts again. You can allow extra apps, for example a health app."),
            Item("🚶", "Prove you are up", "Settings → Morning lock. Walk 30 steps or scan a barcode that you saved, and the morning lock ends early. It still counts as done."),
            Item("🌅", "Morning routine", "Your habits show on the morning lock. Tick them all, and the phone opens 5 minutes early. Choose which ones in Settings → Morning lock."),
            Item("🌙", "Night lock", "Settings → Night lock. The whole phone is locked from bedtime until your last alarm rings, or until the \"Opens by\" time. A change during the night starts the next night."),
            Item("🧠", "Cards before sleep", "In the first hour of the night lock, tap 5 cards before sleep. Sleep helps you keep what you learned last."),
            Item("📖", "Study mode", "Study → Set the timer. Choose what, how long and how, then put your phone away. The phone is locked until the time is done. Settings → Study has the daily plan and allowed apps."),
            Item("👥", "Study with a friend", "Study → Set the timer → Study with a friend now, or tap a friend in Friends. Both of you study at the same time. You see their timer on your lock screen, and when they stop early."),
            Item("👥", "Study rooms", "Study → Set the timer → Study with a group now. Your timer starts, and the others in the group can join for as long as somebody studies. 8 people at most."),
            Item("📅", "Fixed times", "Study → Set the timer → Study with a friend each week. When your friend says yes, both phones ask you at that time. Tap it to change or stop it."),
            Item("🗓️", "Reading plans", "Study → Reading plans. Pick a part of the Bible, or type a book and its pages. Tap a plan to change your place or the amount."),
            Item("🎓", "Exams", "Study → Coming up → Add. Type the day and the chapters, and tick each chapter when it is done. You get a notice 7, 3 and 1 days before. The cards that you make for an exam come back once more just before it."),
            Item("📷", "Cards from a book page", "Learn or Study → Make cards from a book page. Photograph one page or more, correct the text, then check the cards. The picture stays on your phone."),
            Item("📱", "Study widget", "Hold your home screen → Widgets → Locked In. It shows today's minutes and the next subject. Start begins a session at once."),
            Item("🌅", "Sky widget", "Settings → Appearance → Add sky widget. It shows the sky of this hour, with the sun at the time now and your classes and study blocks on its way."),
            Item("🧠", "Hard cards", "Study → Hard cards. It shows the cards that you forgot 3 times or more. Change a card, pause it, or with an AI key split it into small cards or add a memory hook. A changed card starts again as new."),
            Item("📊", "Coming back", "Study → Memory. A bar for each of the next 14 days shows how many cards come back. Late cards count for today."),
            Item("📅", "Exam season", "With 2 or more exams, Study → Coming up shows all of them on one time line. Green is the share of chapters done. The line is today."),
            Item("📅", "Your study days", "On an exam page, one square for each day to the exam. Green: you studied for it. Gold: the exam."),
            Item("📄", "Revision sheet", "On an exam page, tap Revision sheet. You get a PDF with all the cards of the exam. Fold it on the line to test yourself."),
            Item("🌅", "Exam morning", "Plan the morning of an exam. The app works back from the start time and sets your wake-up alarm."),
            Item("🔁", "Re-read plan", "Finished chapters come back after 1, 3, 7, 14 and 30 days, so you keep them fresh until the exam."),
            Item("🎯", "Grade goal", "Enter coursework marks and weights to see the exact mark you need on the final exam, with a live what-if slider."),
            Item("✅", "Exam readiness", "See how ready you are for each exam in one score, and jump straight to the weakest part."),
            Item("📌", "Cheat sheet", "Pin formulas, dates and key facts for each exam, and export them as a compact PDF."),
            Item("📤", "Share timeline", "Make a picture or text summary of your exam timeline and next 7 days to send to a friend. Everything stays on your phone until you share it."),
            Item("📝", "Mistake notebook", "Log what went wrong in a past paper. See your most common reason and make cards from your mistakes."),
            Item("🧘", "Calm", "Breathe with a circle that grows and shrinks, and tell the app how you feel about your exams. It reminds you when an exam is near. The answers stay on your phone."),
            Item("⏱️", "Past paper", "On an exam page, tap Past paper. The phone times a real paper and shows the mark that you should be at. Type your score at the end and see it grow."),
            Item("🗓️", "Week plan", "Study → Coming up → Week. It shows the next 7 days with your classes and your study blocks. Tap Add to your calendar to send them to your calendar app."),
            Item("🎒", "Exam-day kit", "On an exam page, tap Exam-day kit. Tick each thing that you pack. On the day before the exam, Today tells you what is left."),
            Item("✏️", "Blurt", "On an exam page, write all you remember. A ring shows how many of the cards your text holds. Then review the missed ones."),
            Item("⚡", "Cram", "The day before an exam, Today shows Cram. An exam page has it too. Missed cards come back until you know them all."),
            Item("🎓", "Exam countdown", "The sky widget on your home screen shows your next exam in the last 2 weeks."),
            Item("🎓", "Exam warm-up", "On the day of an exam that has cards, Today shows Warm up. You review up to 10 cards of the exam, the hardest first, and then you are ready."),
            Item("📈", "Exam results", "You → Exam results. A dot for each exam: hours of study across, your mark up. The line shows your trend."),
            Item("💡", "After an exam", "A day after an exam, Today asks how it went: hard, so-so or good. Write one thing to do differently. The New exam page shows it the next time."),
            Item("🤝", "Share your cards", "All cards → Share these cards as a list. A friend pastes the text into Write a new card → A list."),
            Item("📝", "Paste a list", "All cards → Write a new card → A list. One card on each line: question, then a dash, semicolon, equals sign or tab, then the answer."),
            Item("🃏", "All cards", "Study → All cards. The arc shows how sure you are to know a card now. Weak cards come first. A fix to the text keeps what you remember."),
            Item("✏️", "Write your own cards", "All cards → Write a new card. A question and an answer, or a sentence with gaps. Pick an exam, and the cards come back before it."),
            Item("✏️", "Type the answer", "Settings → Review. Short answers ask you to type them, or to say them with the microphone. We check the answer and suggest a rating."),
            Item("🃏", "Pocket cards", "Settings → Reminders. One due card in a notification every 2 to 6 hours, from 9am to 9pm."),
            Item("🃏", "Study flashcards", "After a session, tap Write what you learned. Check the cards and save them. With an AI key or Pro, the AI writes them from your text. Without one, the app makes simple cards."),
            Item("📝", "Homework", "Study → Coming up → Add → Homework. Type what it is, the day and how long it takes. The app divides the work over the days before and puts it in the plan for today. You get a notice the day before."),
            Item("🌅", "Best hours", "Study → Best hours. It shows at which hours you remember most and study in quiet. If you want it, exams and homework go to your best hour in the plan."),
            Item("🗓️", "Timetable", "Study → Timetable. Add each class with its days and times. The plan for today shows filled classes and outlined study blocks. Tap a block to start. If you start late, the plan moves."),
            Item("☕", "Breaks", "Study → Set the timer → Breaks. After 15, 25 or 50 minutes, you rest. The phone stays locked, and you can skip a break. There are no breaks when you study with others."),
            Item("🌧️", "Study sounds", "Study → Set the timer → Sound. Rain, waves, deep noise or soft noise. Your phone makes them itself. You can change the sound during study. In silent study they need headphones."),
            Item("🎯", "Subject goals", "Study → Set the timer → This week by subject. Tap + Goal and choose minutes a week. Tap a subject to see its last 6 weeks."),
            Item("🤫", "Silent study", "The timer stops when people talk, and runs again when the room is quiet. Your phone checks the sound itself and saves none of it. The plain timer does not listen."),
            Item("🌬️", "Mindful gate", "A breathing pause before distracting apps and sites. It grows each time you open the app that day. Pick a reason to go in, or tap Back out for XP."),
            Item("🏦", "Screen-time bank", "You get 20 free minutes a day. A lesson adds 30 minutes. Each right card adds 1 minute. Gated apps use time from the bank."),
            Item("⌛", "Daily limits", "Set a time limit per app or site. At the limit, it locks until midnight."),
            Item("🚫", "Shorts & Reels", "Block Shorts and Reels, and keep the rest of the app. Experimental."),
            Item("🎯", "Focus", "Start a focus session from Today, the Quick Settings tile or a long press on the app icon. Type your task. Distracting apps and sites are blocked."),
            Item("🔕", "Silence during focus", "Settings → Reminders. Turns on Do Not Disturb during focus, and turns it off after."),
            Item("📅", "Schedules", "Repeating focus blocks, for example Study 9–12 on weekdays, or Bedtime. A notice comes 15 minutes before each one."),
            Item("🌙", "Quiet hours", "Settings → Schedules. During work or school: no lesson, no gate, no reminders."),
            Item("🛡️", "Strict mode", "Make the exit harder: hold and give a reason, type a phrase, or wait 2–30 minutes."),
            Item("⏸️", "Pause", "Turn off the lesson, the gate and focus blocking for a while, for example on a sick day."),
        )),
        Section("Progress and friends", listOf(
            Item("📈", "You tab", "Your level is a mountain. The light shows how far you are to the next level. Below it: your numbers, your weeks and your screen time."),
            Item("📊", "Weekly report", "In You: learning time, distracting time, top apps, your reasons and a 24-hour clock of when urges hit. Tap share to send a short text."),
            Item("👋", "Friends", "Friends tab → turn on. Share your code or type a friend's code. Tap a friend to cheer them on."),
            Item("🏆", "Leagues", "Each week you join a league of up to 20 people. Finish in the green zone to move up on Monday."),
            Item("☀️", "Morning challenge", "Tap a friend → Start a 7-day morning challenge. It starts the day after your friend accepts. Each of you sees the other's days."),
            Item("☀️", "Your year", "You → Your year in one picture. Your phone makes it. Your name is on it only if you want that."),
            Item("🔐", "Privacy", "Your name, emoji, XP, streak and level go to the server, your finished mornings if you join a challenge, and your timer when you study with a friend. Notices go through Google with no names in them. Delete your data in Settings → Privacy."),
        )),
        Section("Reminders", listOf(
            Item("🔥", "Streak at risk", "After 7 pm, if you have not kept your streak yet."),
            Item("🌙", "Daily recap", "At 9 pm: minutes learning, minutes distracting and pickups. Not on Sunday."),
            Item("📊", "Weekly report", "Sunday after 6 pm."),
            Item("👏", "Cheers and league", "When a friend cheers you on, it arrives at once. You also hear when someone passes you in your league."),
            Item("⚙️", "Turn them off", "Settings → Reminders. Each one has its own switch. No reminders in quiet hours or while paused."),
        )),
        Section("Locked In Pro", listOf(
            Item("⭐", "Free trial", "Settings → Locked In Pro → Start the free trial. 7 days, no card."),
            Item("💳", "Buy Pro", "Settings → Locked In Pro → pick a plan. You pay on a Stripe page. Pro turns on by itself on that phone."),
            Item("🔑", "Your key", "A Pro key looks like LI-XXXX-XXXX-XXXX. We email it to you. Type it on another phone to get Pro there. One key works on up to 3 phones."),
            Item("📧", "Lost key", "Pro screen → \"Lost your key? Email it to me\". Type the email you paid with."),
            Item("🤖", "AI with no key", "Pro uses Locked In AI when you have no Gemini key. Your own key comes first."),
            Item("☁️", "Cloud backup", "Once a day, locked with your key. Restore it from the Pro screen."),
            Item("🤝", "Accountability partner", "Tap a friend → Make accountability partner."),
            Item("👥", "Study groups", "Friends → Groups. Anyone can join with a code. Pro makes groups."),
            Item("📈", "Insights", "6 months of trends in the You tab."),
            Item("📅", "Limits on free", "Free has 2 schedules and Hold to exit. Pro has more."),
        )),
        Section("Home screen and backup", listOf(
            Item("📱", "Widget", "Long-press the home screen → Widgets → Locked In. Drag it to the home screen. The large size shows the most."),
            Item("👆", "Shortcuts", "Long-press the app icon for Lesson, Focus or Review."),
            Item("🟦", "Quick Settings tile", "Add the Focus tile to start a 25-minute focus session."),
            Item("💾", "Backup", "Settings → Backup & about → Save a backup. One file moves everything to a new phone. It has your AI keys, so keep it private."),
            Item("🛠️", "Crash reports", "If the app crashes, it shows the error the next time and asks if it may send it. It has no name and no ID."),
            Item("⬇️", "Updates", "Settings → Backup & about → Check for updates."),
        )),
    )

    /** Notes newer than [seen], up to [current]. */
    fun since(seen: Int, current: Int) = NOTES.filter { it.build in (seen + 1)..current }

    /** What to show at app start, or null. A user who never saw this popup gets the full tour. */
    fun pending(current: Int): Pair<List<Note>, Boolean>? {
        val seen = App.settings.seenBuild
        if (current <= 0 || seen >= current) return null
        if (seen == 0) return NOTES.filter { it.build <= current }.take(1) to true
        val notes = since(seen, current)
        if (notes.isEmpty()) { App.settings.seenBuild = current; return null }
        return notes to notes.any { it.tour }
    }
}

@Composable
fun WhatsNewDialog(notes: List<WhatsNew.Note>, tour: Boolean, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
          Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                SkyScene(440, emptyList(), Modifier.fillMaxWidth().height(230.dp)) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Text(if (notes.isEmpty() && tour) "All features" else "What's new", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                        if (notes.isNotEmpty()) Text(if (notes.size == 1) "Build ${notes[0].build}" else "Builds ${notes.last().build} to ${notes.first().build}", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    }
                }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    notes.flatMap { it.items }.forEach { Entry(it) }
                    if (tour) {
                        if (notes.isNotEmpty()) SectionTitle("All features", Modifier.padding(top = 14.dp))
                        Group { WhatsNew.TOUR.forEachIndexed { i, sec -> if (i > 0) GroupLine(16.dp); Part(sec) } }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            // The clock stays readable when the text goes under it.
            if (scroll.value > 300) Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
          }
            BigButton("Got it", Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 20.dp, vertical = 12.dp), onClick = onClose)
        }
    }
}

/** One part of the list of features. It opens with a tap. */
@Composable
private fun Part(sec: WhatsNew.Section) {
    var open by rememberSaveable(sec.title) { mutableStateOf(false) }
    LineRow(null, sec.title, "${sec.items.size} features", onClick = { open = !open }, end = { Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Close" else "Open", tint = extra.muted) })
    AnimatedVisibility(open) { Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { sec.items.forEach { Entry(it) } } }
}

@Composable
private fun Entry(i: WhatsNew.Item) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Pic(i.emoji, 24.dp)
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(i.title, style = MaterialTheme.typography.titleMedium)
            Text(i.text, style = MaterialTheme.typography.bodyMedium, color = extra.muted)
        }
    }
}
