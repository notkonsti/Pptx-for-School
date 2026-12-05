# Game Brief: Netzläufer

## In your words
Mach mit diesem skill mir ein open world Spiderman Spiel in new york style Welt. Mach ein Spiderman-futuristisches HUD. Mach die Geometrie realistisch von Charakter und Welt. Man soll sich schwingen können, Leute damit abschießen, usw

Antworten: "du entscheidest alles"

**Pitch:** Als eigener Spinnen-Held schwingst du an Netzen durch eine sonnenuntergangsrote New-York-artige Stadt, stoppst Überfälle, indem du Gangster mit Netzen einwickelst, und stellst am Ende den Gangboss auf dem höchsten Turm. *(provisional)*

**Genre:** Open-World-Superhelden-Action (action-adventure + character-action, Traversal aus parkour) *(inferred (strong))*

**Controls:** WASD laufen, Maus drehen (Klick sperrt den Zeiger), Leertaste springen / in der Luft halten = Netz schwingen (loslassen = abspringen), Shift Sprint/Zip-Sprung, linke Maustaste Netzschuss (Gegner einwickeln), rechte Maustaste / F Schlag, Q Ausweichen, E Netz-Zip zum anvisierten Punkt, P Pause, M Ton. *(provisional)*

**Question:** Fühlt sich das Schwingen zwischen den Hochhäusern schnell und frei genug an, dass man gern von Überfall zu Überfall fliegt? *(inferred (strong))*

**Hooks:** Physikalisches Pendel-Schwingen an echten Hauskanten (das Netz hängt sich an das nächste Gebäude über dir) und Netzschüsse, die Gegner Stück für Stück einwickeln. *(provisional)*

**Intent:** -

## Look and references
- Look: realistisch proportionierte 3D-Stadt, Manhattan-artiges Raster mit Avenues und Straßen, Hochhäuser unterschiedlicher Höhe mit Fensterrastern, Gesimsen, Wassertürmen auf Dächern, Art-déco-Spitzen auf den höchsten Türmen; gelbe Taxis, Autos und Fußgänger auf den Straßen; Sonnenuntergang (warmes Orange am Horizont, blauer Dunst in der Ferne). Held: realistische menschliche Proportionen (ca. 1,8 m, 8 Kopfhöhen), gegliedert mit Rumpf, Kopf, Ober-/Unterarmen, Ober-/Unterschenkeln, eigener Anzug in Mitternachtsblau mit cyan leuchtenden Schaltkreis-Linien und einem leuchtenden V-Visier. Futuristisches HUD in Cyan und Orange: gebogene Lebens- und Netzflüssigkeits-Leisten, Höhenmesser, Geschwindigkeit, Kompassband, Minikarte als Radar, Zielmarkierungen für Überfälle, Fadenkreuz das anzeigt, wo das Netz haftet. Signatur-Detail: das Netz als heller, leicht durchhängender Strang mit Glanz. Jede Figur gezeichnet, keine Emoji, keine einfachen Kreise. *(provisional)*
- References: Open-World-Superheldenspiele allgemein (Tempo, Höhe, Stadt als Spielplatz); Mirror's Edge (Bewegung als Spielgefühl). *(guessed)*
- View: 3D · Camera: hinter dem Helden über der Schulter, Maus dreht frei (`orbit`), weitet sich mit der Geschwindigkeit. *(provisional)*

## First minute
Man steht auf einem Dach mitten in der Stadt, der Sonnenuntergang vor sich. Ein Hinweis zeigt: Leertaste springen, in der Luft gedrückt halten zum Schwingen. Man springt vom Dach, hält Leertaste, das Netz schießt nach oben an eine Hauskante und man pendelt über die Avenue; loslassen schleudert einen nach vorn. Nach ca. 30-45 s erscheint ein orangefarbener Marker "ÜBERFALL" im HUD und auf dem Kompassband; man schwingt hin, landet, schießt mit Linksklick Netze auf die Gangster, bis sie eingewickelt sind, und schlägt den letzten. "ÜBERFALL GESTOPPT 1/10".

## Challenge
Der erste Überfall (3 Schläger) kommt in der ersten Minute; sie greifen im Nahkampf an. Ab Überfall 3 kommen Schützen mit Pistolen (Projektile, denen man ausweichen muss), ab Überfall 5 schwere Brutes, die viele Netze brauchen und nur durch Schläge nach dem Einwickeln fallen. Netzflüssigkeit ist begrenzt und lädt langsam nach. Bei 0 Leben: Held landet auf dem nächsten Dach mit voller Gesundheit, der aktuelle Überfall setzt sich zurück. Nach 10 Überfällen erscheint der Boss auf dem höchsten Turm. *(provisional)*

## Core loop
- Schwingen durch die Stadt zum nächsten Überfall-Marker.
- Gangster mit Netzen einwickeln, schlagen, ausweichen.
- Überfall gestoppt: Punkte, Netzflüssigkeit wieder voll, nächster Marker erscheint woanders.
- Nach 10 Überfällen: Bosskampf auf dem höchsten Turm, dann Ergebnis.

## Goal & fail state
- Ziel: 10 Überfälle stoppen, dann den Gangboss auf dem höchsten Turm besiegen. *(provisional)*
- Niederlage weich: K.O. setzt dich auf ein Dach zurück, der laufende Überfall beginnt neu. *(provisional)*

## Features
- [x] Netzschwingen mit Pendelphysik an Gebäudekanten, Abspringen mit Schwung, Zip-Netz
- [x] Offene Stadt im Manhattan-Raster mit realistischen Hochhäusern, Wassertürmen, Verkehr und Fußgängern
- [x] Realistisch proportionierter, gegliederter Held mit Animation (laufen, schwingen, fallen, schlagen)
- [x] Netzschuss, der Gegner einwickelt, plus Schlag und Ausweichen
- [x] 3 Gegnerarten, jede greift anders an: Schläger (Nahkampf), Schütze (Fernkampf), Brute (schwer, Ansturm)
- [x] Futuristisches HUD: Leben, Netzflüssigkeit, Höhe, Tempo, Kompass, Radar-Minikarte, Ziel-Marker, Haft-Fadenkreuz
- [x] 10 Überfälle an wechselnden Orten und ein Bosskampf
- [x] Start, Pause, Ergebnis, Stumm-Schalter, Ton über Web Audio

## Your systems
- Netzschwingen · in the slice
- Netze auf Leute schießen · in the slice
- Open World Stadt · in the slice
- Futuristisches HUD · in the slice

## Keep
-

## Avoid
- Name, Kostüm, Figuren, Logos und HUD von Spider-Man oder anderen Marvel-Spielen.

## Out of scope
- Eine Weltkarte mit Schnellreise: grow it
- Mehrere Questreihen und Story-Zwischensequenzen: grow it
- Neue Fähigkeiten über Zeit: add it as a feature
- Anvisieren eines einzelnen Gegners mit fester Kamera: change it after play

## Build order
1. Die Scheibe: Stadt, Held, Schwingen, Netzschuss, HUD, 10 Überfälle mit 3 Gegnerarten, Boss, Ergebnis; weiche Niederlage.
2. Feinschliff des Schwunggefühls nach dem ersten Spielen.

---
**Kill condition:** Wenn sich das Schwingen nach zwei Tuning-Runden immer noch zäh oder unkontrollierbar anfühlt.

**Who it's for / what they feel:** Spieler, die die Freiheit wollen, hoch über einer Stadt zu fliegen und sich wie ein Held zu fühlen.

**Games you love / don't:** Spider-Man-Spiele (der Wunsch), nur als Genre-Vorbild. *(inferred (strong))*
