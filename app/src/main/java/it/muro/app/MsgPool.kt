package it.muro.app

class Pool(
    val generic: List<String>,
    val why: List<String>,
    val streak: List<String>,
    val start: List<String>,
    val near: List<String>,
    val fire: List<String>,
    val worried: List<String>,
    val morning: List<String>,
    val afternoon: List<String>,
    val evening: List<String>,
    val night: List<String>,
    val stats: List<String>
)

/**
 * Segnaposto: {why} il tuo perche', {n} giorni di serie, {n1} giorni di serie + 1, {left} giorni a 5,
 * {c} chiusure di oggi, {min} minuti risparmiati oggi, {t} chiusure totali.
 */
object MsgPool {
    val IT = Pool(
        generic = listOf(
            "Un Short in meno è un minuto in più per te.",
            "Il telefono è uno strumento. Oggi decidi tu.",
            "Stai costruendo un muro contro lo scroll, mattone dopo mattone.",
            "Ogni volta che non apri, vinci.",
            "Il tuo tempo vale più di un video da 15 secondi.",
            "Respira. Non ti sta sfuggendo niente.",
            "Una cosa alla volta. Adesso: una sola.",
            "Nessun feed ha mai finito di aggiornarsi. Tu puoi fermarti.",
            "Meno schermo, più vita. Semplice, non facile: ma ci stai riuscendo.",
            "Argi fa la guardia. Tu fai quello che conta.",
            "La noia non è un problema. È lo spazio dove nascono le idee.",
            "Chi controlla l'attenzione controlla la giornata.",
            "Piccoli blocchi, grandi giornate.",
            "Hai già scelto una volta. Ora basta confermare.",
            "Quel video non scappa… e non ti serve.",
            "Ogni chiusura è un favore che fai al te di stasera.",
            "Sei più forte dell'algoritmo. Argi tifa per te.",
            "Lo scroll è una porta che si apre da sola. Noi la teniamo chiusa.",
            "Prenditi un minuto vero: guarda fuori dalla finestra.",
            "Un giorno alla volta, una serie alla volta.",
            "Il futuro che vuoi non si costruisce scrollando.",
            "Se ti viene voglia di aprire, aspetta 10 secondi. Passa.",
            "Stai usando il telefono, non è lui che usa te.",
            "Argi è orgoglioso di te. Sul serio.",
            "Anche questo impulso passerà. Aspettalo.",
            "Il cervello ama le scorciatoie. Tu ami le cose fatte bene.",
            "Fai qualcosa che tra un anno ti farà dire: ne è valsa la pena.",
            "Meno rumore, più te.",
            "Il silenzio dello schermo è un lusso. Goditelo.",
            "Oggi puoi essere la persona che vorresti essere."
        ),
        why = listOf(
            "Ricordati perché hai iniziato: «{why}»",
            "Il tuo perché: «{why}». Vale più di un feed.",
            "«{why}» — l'hai scritto tu. Vai a farlo.",
            "Prima di aprire qualcosa, rileggi: «{why}»",
            "Ogni giorno pulito ti avvicina a «{why}».",
            "Hai scritto: «{why}». Argi non lo dimentica.",
            "Questo scroll ti porta verso «{why}»? No. Allora lascia stare.",
            "Per «{why}» vale la pena resistere ancora un po'.",
            "Le tue parole: «{why}». Trasformale in una giornata.",
            "Non è per Argina. È per «{why}».",
            "«{why}». Se è importante, non passa da un feed.",
            "Argi ti ricorda: «{why}»."
        ),
        streak = listOf(
            "{n} giorni senza scroll. Non spezzare la serie!",
            "Serie di {n}: ogni giorno pesa di più.",
            "Giorno {n}. Continua così, campione.",
            "{n} giorni di fila: il tuo cervello ti ringrazia.",
            "Hai {n} giorni di serie. Valgono più di qualsiasi Reel.",
            "Ancora un giorno e arrivi a {n1}!",
            "La serie di {n} giorni è tua. Proteggila.",
            "{n} giorni: nessuno te li può togliere."
        ),
        start = listOf(
            "Primo passo fatto: la serie è partita.",
            "Il difficile è iniziare, e hai iniziato.",
            "Un giorno pulito è già una vittoria. Ripetilo domani.",
            "Argi ha acceso il contatore. Adesso tocca a te tenerlo vivo."
        ),
        near = listOf(
            "Ancora {left} giorni e la serie diventa di fuoco 🔥",
            "Mancano {left} giorni al fuoco. Argi non vede l'ora.",
            "Sei vicino alla serie di fuoco: {left} giorni e ci sei."
        ),
        fire = listOf(
            "🔥 {n} giorni: sei in fiamme!",
            "Serie di fuoco: {n} giorni. Non fermarti ora.",
            "Argi è in fiamme di orgoglio: {n} giorni!",
            "Con {n} giorni sei ufficialmente inarrestabile.",
            "Fuoco puro. {n} giorni senza scroll.",
            "Una serie così si racconta. Condividila!",
            "{n} giorni: tra poco non ti ricorderai nemmeno degli Shorts.",
            "Brucia più la tua serie di qualsiasi tendenza.",
            "La tua serie scalda più di un feed. 🔥",
            "{n} giorni di disciplina. Questo è carattere."
        ),
        worried = listOf(
            "Oggi la serie riparte. Un giorno pulito basta per iniziare.",
            "Si cade, si riparte. Argi è qui.",
            "La serie si è fermata, la tua testa no. Ricomincia da adesso.",
            "Nessun rimprovero. Si riparte da zero, ma con più esperienza.",
            "Argi è un po' preoccupato. Ma crede in te.",
            "Un Recupero non è un fallimento: è un dato. Ora si riparte."
        ),
        morning = listOf(
            "Buongiorno! Prima del telefono: un bicchiere d'acqua.",
            "Una mattina libera dallo scroll è una giornata tua.",
            "Il primo sguardo della giornata è il più prezioso. Non regalarlo a un feed.",
            "Colazione, un po' di luce, poi (forse) il telefono.",
            "Oggi parti con il vantaggio: nessun feed ti ha ancora rubato niente.",
            "Che cosa vuoi fare di bello oggi? Decidilo prima di aprire qualunque app."
        ),
        afternoon = listOf(
            "Pausa senza scroll: prova a guardare fuori per un minuto.",
            "Pomeriggio: la concentrazione è un muscolo. Allenala.",
            "Hai ancora ore buone davanti. Usale per te.",
            "Alzati, fai due passi. Il feed sarà uguale quando torni… e non ti servirà.",
            "A metà giornata la voglia di distrarsi sale. È normale. Resisti.",
            "Un caffè e una cosa fatta: meglio di mille video."
        ),
        evening = listOf(
            "Sera tranquilla: lo scroll di notte ruba il sonno.",
            "La giornata finisce meglio senza 40 video di fila.",
            "Stasera fai qualcosa che domani ricorderai.",
            "Chiudi la giornata con una cosa bella, non con un feed.",
            "Se stasera resisti, domani ti svegli più leggero.",
            "Un libro, una chiamata, una passeggiata: tutto vince su uno Short."
        ),
        night = listOf(
            "È tardi. Il sonno batte qualsiasi video.",
            "Posa il telefono: domani ti ringrazierai.",
            "Gli Shorts alle due di notte non hanno mai migliorato niente.",
            "Argi dorme. Fallo anche tu.",
            "Il domani migliore comincia con una notte intera.",
            "Stai ancora sveglio? Respira, spegni lo schermo, riposa."
        ),
        stats = listOf(
            "Oggi ti ho protetto {c} volte. Circa {min} minuti tornati a te.",
            "{c} chiusure oggi: Argi lavora, tu vivi.",
            "Da quando ci sei: {t} chiusure. Una marea di tempo recuperato.",
            "{t} volte hai evitato lo scroll. Non è poco.",
            "Oggi {c} tentazioni respinte. Bel lavoro di squadra."
        )
    )

    val EN = Pool(
        generic = listOf(
            "One less Short is one more minute for you.",
            "Your phone is a tool. Today, you decide.",
            "You're building a wall against scrolling, brick by brick.",
            "Every time you don't open it, you win.",
            "Your time is worth more than a 15-second video.",
            "Breathe. You're not missing anything.",
            "One thing at a time. Right now: just one.",
            "No feed has ever finished updating. You can stop.",
            "Less screen, more life. Simple, not easy: and you're doing it.",
            "Argi is on guard. You do what matters.",
            "Boredom isn't a problem. It's where ideas are born.",
            "Whoever controls attention controls the day.",
            "Small blocks, big days.",
            "You already chose once. Now just confirm it.",
            "That video isn't going anywhere… and you don't need it.",
            "Every closure is a favor to tonight's you.",
            "You're stronger than the algorithm. Argi is cheering for you.",
            "Scrolling is a door that opens by itself. We keep it shut.",
            "Take a real minute: look out of the window.",
            "One day at a time, one streak at a time.",
            "The future you want isn't built by scrolling.",
            "If you feel like opening it, wait 10 seconds. It passes.",
            "You're using the phone, it isn't using you.",
            "Argi is proud of you. Really.",
            "This urge will pass too. Let it.",
            "Your brain loves shortcuts. You love things done well.",
            "Do something a year from now you'll say was worth it.",
            "Less noise, more you.",
            "A quiet screen is a luxury. Enjoy it.",
            "Today you can be the person you want to be."
        ),
        why = listOf(
            "Remember why you started: “{why}”",
            "Your why: “{why}”. It's worth more than a feed.",
            "“{why}” — you wrote it. Go do it.",
            "Before opening anything, reread: “{why}”",
            "Every clean day brings you closer to “{why}”.",
            "You wrote: “{why}”. Argi doesn't forget.",
            "Is this scroll taking you toward “{why}”? No. Then let it go.",
            "For “{why}”, it's worth resisting a little longer.",
            "Your words: “{why}”. Turn them into a day.",
            "It's not for Argina. It's for “{why}”.",
            "“{why}”. If it matters, it doesn't come from a feed.",
            "Argi reminds you: “{why}”."
        ),
        streak = listOf(
            "{n} days without scrolling. Don't break the streak!",
            "A streak of {n}: every day weighs more.",
            "Day {n}. Keep going, champ.",
            "{n} days in a row: your brain says thanks.",
            "You have a {n}-day streak. Worth more than any Reel.",
            "One more day and you reach {n1}!",
            "The {n}-day streak is yours. Protect it.",
            "{n} days: nobody can take them away."
        ),
        start = listOf(
            "First step done: the streak has started.",
            "Starting is the hard part, and you started.",
            "One clean day is already a win. Repeat it tomorrow.",
            "Argi started the counter. Now it's up to you to keep it alive."
        ),
        near = listOf(
            "{left} more days and your streak catches fire 🔥",
            "{left} days to fire. Argi can't wait.",
            "Close to the fire streak: {left} days to go."
        ),
        fire = listOf(
            "🔥 {n} days: you're on fire!",
            "Fire streak: {n} days. Don't stop now.",
            "Argi is on fire with pride: {n} days!",
            "With {n} days you're officially unstoppable.",
            "Pure fire. {n} days without scrolling.",
            "A streak like this deserves to be shared!",
            "{n} days: soon you won't even remember Shorts.",
            "Your streak burns brighter than any trend.",
            "Your streak warms you more than a feed. 🔥",
            "{n} days of discipline. That's character."
        ),
        worried = listOf(
            "Today the streak restarts. One clean day is enough to begin.",
            "You fall, you restart. Argi is here.",
            "The streak stopped, your mind didn't. Restart now.",
            "No scolding. Back to zero, but with more experience.",
            "Argi is a little worried. But believes in you.",
            "A Recovery isn't failure: it's data. Now we restart."
        ),
        morning = listOf(
            "Good morning! Before the phone: a glass of water.",
            "A scroll-free morning is a day that's yours.",
            "The first look of the day is the most precious. Don't give it to a feed.",
            "Breakfast, some daylight, then (maybe) the phone.",
            "You start today with an advantage: no feed has stolen anything yet.",
            "What do you want to do today? Decide before opening any app."
        ),
        afternoon = listOf(
            "A scroll-free break: try looking outside for a minute.",
            "Afternoon: focus is a muscle. Train it.",
            "You still have good hours ahead. Use them for you.",
            "Stand up, take a few steps. The feed will be the same when you're back… and you won't need it.",
            "Mid-day the urge to get distracted rises. It's normal. Hold on.",
            "A coffee and one thing done beats a thousand videos."
        ),
        evening = listOf(
            "Quiet evening: scrolling at night steals your sleep.",
            "The day ends better without 40 videos in a row.",
            "Tonight do something you'll remember tomorrow.",
            "End the day with something good, not a feed.",
            "If you resist tonight, you wake up lighter tomorrow.",
            "A book, a call, a walk: all of them beat a Short."
        ),
        night = listOf(
            "It's late. Sleep beats any video.",
            "Put the phone down: tomorrow you'll thank yourself.",
            "Shorts at 2 a.m. never improved anything.",
            "Argi is asleep. Do the same.",
            "A better tomorrow starts with a full night.",
            "Still awake? Breathe, turn off the screen, rest."
        ),
        stats = listOf(
            "Today I protected you {c} times. About {min} minutes back to you.",
            "{c} closures today: Argi works, you live.",
            "Since you started: {t} closures. A lot of time won back.",
            "{t} times you avoided the scroll. That's not small.",
            "Today {c} temptations turned away. Nice teamwork."
        )
    )
}
