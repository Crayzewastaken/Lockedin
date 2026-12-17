# Locked In

Locked In turns your phone into a teacher. Each morning, your first unlock opens a short lesson: a YouTube video from channels you chose, then a quiz. What you learn becomes flashcards that come back just before you would forget them. Distracting apps get a breathing pause, and you pay for them with minutes you earn by learning.

There is **always** a way out. Every lock screen has a **Hold to exit** button. See [Emergency exit](#emergency-exit).

## Install

1. On your Android phone, open the [latest release](../../releases/latest).
2. Download `LockedIn.apk` and open it. If Android asks, allow installs from your browser.
3. Open Locked In and follow the 8 setup steps.
4. Turn on the accessibility service when the app asks. Without it, the lesson lock, the gate and focus mode do not work.

Updates: open **Settings → Updates → Check for updates** in the app.

## The daily lesson

1. **When it starts.** Your first unlock in the time window (default 5:00–13:00) opens the lesson. If an alarm is due within 2 hours, it waits. Work or school hours can switch it off.
2. **The video.** The app picks a video from your genres that fits your length. Lengths: Quick (5–15 min), Short (15–30), Medium (30–60), Long (60–90) or Deep dive (90+). You can also queue your own videos: paste a link, or share a video from the YouTube app to Locked In.
3. **Watching.** Rewinding is fine. Skipping ahead does not count, and speed-ups do not count either. "To furthest" jumps back to where you were.
4. **The quiz.** Score 70% (you can change this) to pass. If you miss, the app shows what you missed and the time in the video, then you try again.
5. **Explain it back.** Optional. Write the main idea in your own words. With an AI key, the AI grades it and gives feedback.
6. **Done.** You get XP, screen-time minutes and a streak day. The quiz becomes flashcards.

**Breaks:** up to 15 minutes per lesson (5, 10 or 15 at a time). A timer shows in your notifications.

**Extra lessons:** after today's lesson, "Do another lesson" starts one that does not lock the phone.

## Review (spaced repetition)

- Cards use **FSRS-6**, the modern scheduler that Anki also offers. Each card comes back when your chance of recall drops to your target (default 90%).
- Flashcards: flip, then rate Forgot / Hard / Good / Easy. Each button shows when the card comes back.
- Missed cards come back once more in the same session.
- New cards per day and target recall are in Settings.

## Mindful gate and screen-time bank

- Pick your distracting apps (Instagram, TikTok, X, Snapchat, Reddit and so on).
- When you open one, a breathing pause comes first. It grows a little each time you open the app that day. Studies of this kind of pause (the "one sec" study, PNAS 2023) show about 57% fewer opens.
- Then you choose: **Back out** (+2 XP), **review 5 cards** to earn time, or open the app for 5, 10 or 15 minutes.
- Time in those apps comes from your **screen-time bank**: 20 free minutes a day, +30 minutes per lesson, +1 minute per right review card.
- Optional: block YouTube Shorts and Instagram Reels. This is experimental, because the apps can change their screens.

## Focus mode

Start 25, 50 or 90 minutes of focus on the Today screen. Distracting apps are blocked until the timer ends. You get 1 XP per 5 minutes, plus 10 XP for finishing.

## Progress (the Duolingo part)

- **XP and levels** from lessons, reviews, focus and backing out of apps.
- **Daily goal**: Casual 20, Regular 50, Serious 100 or Intense 150 XP.
- **Streak** with **freezes**: you earn one freeze every 7 streak days (you can hold 2). A freeze covers a missed day.
- **3 daily quests** and a +20 XP chest when all three are done.
- **Personal league**: Bronze to Master. You compete with your own last 4 weeks, not with strangers.
- **Badges**, a 16-week heatmap and weekly charts on the You tab.

## AI (optional, free options)

The app works without AI: it builds fill-in-the-blank questions from the captions. An AI key gives a summary, key takeaways, real questions, flashcards and feedback on your explanation.

| Provider | Cost | Get a key |
|---|---|---|
| Gemini (recommended) | Free tier | aistudio.google.com/apikey |
| Groq | Free tier | console.groq.com/keys |
| OpenRouter | Free models | openrouter.ai/keys |
| Claude | Paid | console.anthropic.com |

- If a video has no captions, Gemini can watch the video itself.
- The app tries the providers in the order above. If one fails, it tries the next.
- Keys stay on your phone. Requests go straight from your phone to the provider.

## Genres and channels

- 11 genres: Business & sales, Educational, Study & productivity, Science & maths, Sports, Fitness & health, Money & investing, Tech & coding, History, Mindset, Languages.
- Each genre brings hand-picked channels. You can add your own channels on the Learn tab.
- The list lives in `app/src/main/assets/genres.json`. The app downloads the newest copy from this repo once a day, so you can change channels without a new APK.

## Emergency exit

- Every lock screen has **Hold to exit** at the top right. Hold it for 2 seconds.
- Pick a reason. You can also pause Locked In for 24 hours.
- The exit is saved in your history. Your streak uses a freeze if you have one.
- Safety nets: the lesson unlocks by itself after 150 minutes (you can change this). If the lock screen fails to open many times in a row, the app lets go.
- **Settings → Pause** turns everything off for 1 hour up to 1 week.

## Privacy

- Your data stays on your phone (Room database and preferences). It goes to a server only if you turn on a feature that needs one, for example Friends. [PRIVACY.md](PRIVACY.md) names each of them.
- The accessibility service checks which app is open. For the Shorts/Reels blocker, it also checks which screen of that app is open. It does not read your text or messages.
- Network requests go to YouTube (videos, captions, channel feeds), to GitHub (genre list and updates) and to the AI provider whose key you added.

## Build it yourself (Linux)

```bash
sudo apt install openjdk-21-jdk
# Android SDK: install Android Studio, or the command-line tools into ~/Android/Sdk
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

Stack: Kotlin 2.1, Jetpack Compose (Material 3), Room, WorkManager, Coil. Minimum Android 8.0 (API 26), target API 35.

CI (`.github/workflows/build.yml`) builds a signed APK on every push to `main` and publishes it as the latest release. It then runs the app on an emulator and pushes screenshots of each screen to the `ui-screens` branch.

Version 3 is a full rewrite. It does not keep data from version 2, so setup runs again after the update.
