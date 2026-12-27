**Română** · [English](README.en.md)

# Dinbox Reborn pentru telefoane Android

**Dinbox Reborn** este aplicația IPTV **Dinbox** pentru telefon (versiunea 5.1), reparată: o versiune
neoficială care folosește același cont. Imaginea nu se mai oprește la fiecare întrerupere a
furnizorului, favoritele rămân pe telefon, iar aplicația se actualizează singură.

Se instalează **lângă** aplicația oficială, nu în locul ei. Dacă nu-ți place, o dezinstalezi și
aplicația oficială rămâne cum era.

> **Aceasta este o versiune beta.** A fost testată pe telefoane simulate (Android 11 și Android 16), cu
> un furnizor simulat, și încercată pe un telefon adevărat. Dacă ceva nu merge pe telefonul tău, scrie la
> [Issues](https://github.com/tassadaru/Dinbox-Reborn-Android/issues): modelul telefonului, versiunea
> de Android și ce ai văzut. Nu pune acolo datele contului.

Ai un televizor, un Fire TV sau un Android TV? Pentru ele există
[Dinbox Reborn pentru TV](https://github.com/tassadaru/Dinbox-Reborn).

<a name="instalare"></a>
## Instalare

1. Deschide pagina aceasta **pe telefon** și apasă:
   [**⬇ Dinbox-Reborn-Android-5.1-fix13-beta2.apk**](https://github.com/tassadaru/Dinbox-Reborn-Android/releases/download/v5.1-fix13-beta2/Dinbox-Reborn-Android-5.1-fix13-beta2.apk) (52 MB)
2. Deschide fișierul descărcat. Prima dată, Android îți cere să permiți browserului să instaleze
   aplicații: activează opțiunea, apoi întoarce-te.
3. Apasă **Instalează**. Google Play Protect poate întreba dacă ești sigur, pentru că aplicația nu
   vine din Google Play.
4. Deschide **Dinbox Reborn** și autentifică-te cu contul tău Dinbox.

**Actualizare:** aplicația verifică singură la pornire dacă există o versiune nouă (și beta) și ți-o propune.
Contul, setările și favoritele rămân. Prima dată, Android cere permisiunea de a instala actualizări.

**Dezinstalare:** ca orice aplicație. Aplicația oficială nu e afectată.

<a name="ce-aduce"></a>
## Ce aduce

### Întreruperi pe care nu le vezi
* **Varianta SD ține locul.** Când furnizorul refuză un canal HD, același canal în SD continuă imediat, în
  aceeași imagine. După 35 de secunde Dinbox încearcă din nou HD-ul și revine singur pe el.
* **Și când deschizi un canal chiar în timpul unei întreruperi:** pornește varianta SD, cu un mesaj scurt.
* **Canalele fără variantă SD adună o rezervă** cât te uiți, rulând foarte puțin mai lent:

  | Canal | Rezervă | Cât de repede |
  |---|---|---|
  | HD cu variantă SD | aproximativ 20 s, de la pornire | viteză normală |
  | 4K | 65 s, cât încape în memorie | cu 3% mai lent |
  | Sport fără variantă SD | 32 s; 62 s când e posibilă o întrerupere | cu 3% mai lent |
  | Restul | 65 s | cu 1% mai lent |

* **Când rezerva se termină**, ultima imagine rămâne pe ecran cu un mesaj, iar Dinbox cere un link nou la
  fiecare 3 secunde, timp de un minut.
* **Canal care nu transmite:** numărătoare de 10 secunde, de 6 ori, apoi un mesaj clar.
* **Imagine care stă pe loc** 5 secunde, deși există rezervă: canalul repornește singur.

### Favorite și liste
* **Favoritele rămân pe telefon**, și dacă furnizorul le pierde sau schimbă numerele canalelor. Cele puse pe
  televizor (prin contul tău) apar și aici.
* **Ține apăsat pe un canal** pentru meniu: redă, adaugă sau scoate de la favorite. În lista de favorite poți și muta
  canalele și alege ordinea: ca în listă, după nume, ultimele adăugate sau ordinea ta.
* **7 canale care nu erau în nicio categorie** au acum una: *AMC*, *Diva*, *Film Cafe*, *Film Cafe HD*,
  *FILMBOX+love&crime*, *DW HD ENG*, *Maria TV*.

### Player
* Player nou (Media3 1.11.1); playerul Android rămâne ca rezervă.
* **Rotița ⚙ de pe imagine:** sunet, subtitrări, calitate (maximă pe Wi-Fi, mereu maximă sau economie de date), formatul imaginii,
  fereastră mică.
* **Fereastră mică:** apasă Acasă, deschide lista de aplicații recente sau treci la altă aplicație, iar canalul continuă
  într-un colț. Dacă ai pus pauză, fereastra nu apare.
* **Sunet cu ecranul blocat:** blochezi telefonul și canalul se aude mai departe. Pe ecranul blocat ai numele canalului,
  pauză și stop, iar la deblocare revine imaginea. Se oprește din ⚙: *Sunet cu ecranul blocat*.
* **Culcat și în picioare:** culcat, imaginea ocupă tot ecranul; în picioare, barele Android rămân vizibile.

### Altele
* **Aplicația este în română,** cu zilele și lunile din programul TV. Pentru engleză: meniul ☰, apoi *Limba / Language*. Dacă telefonul e setat
  pe altă limbă din aplicația originală (rusă, armeană, spaniolă, uzbecă, belarusă), rămâne limba aceea.
* Actualizare de pe GitHub, cu verificarea sumei de control înainte de instalare.
* Scoase din aplicația originală: permisiunile pentru identificatorul de publicitate, accesul la fișierele telefonului și serviciul de statistici Yandex.

<a name="de-stiut"></a>
## De știut
* **Un pic în urma emisiei reale:** aproximativ 25 de secunde pe canalele HD cu variantă SD, până la aproximativ 70 cu rezerva plină.
* **Canalele 4K nu au variantă SD.** O întrerupere înainte ca rezerva să fie plină poate opri imaginea până la un minut.
* **Limba:** numele canalelor, emisiunilor și filmelor vin de la furnizor, iar calendarul pentru alegerea zilei este al Android-ului și urmează limba
  telefonului. Mesajele adăugate de noi sunt în română și engleză.
* **Cu ecranul blocat, canalul folosește în continuare internet,** ca atunci când te uiți. După 10 minute de pauză se oprește singur.
* **Nu există pe telefon:** schimbarea ratei de reîmprospătare, sunetul surround passthrough și VLC, care țin de televizor.
* Aplicația originală acceptă Android 5 sau mai nou. Noi am testat pe Android 11 și 16 simulat;
  fereastra mică din lista de aplicații și sunetul cu ecranul blocat, doar pe Android 16. Versiunea a fost încercată și pe un telefon adevărat.

## Versiuni
| Versiune | Stare | Descărcare |
|---|---|---|
| **5.1-fix13-beta2** | beta, 27 dec. 2026 | [⬇ Dinbox-Reborn-Android-5.1-fix13-beta2.apk](https://github.com/tassadaru/Dinbox-Reborn-Android/releases/download/v5.1-fix13-beta2/Dinbox-Reborn-Android-5.1-fix13-beta2.apk) |

Suma de control SHA-256 e în [`releases/SHA256SUMS`](releases/SHA256SUMS). Detalii în [CHANGELOG](CHANGELOG.md) (în engleză).

## Construiește-l singur
Sursele sunt în `src/`. Ai nevoie de aplicația originală și de cheia ta: vezi [docs/BUILD.md](docs/BUILD.md) (în engleză).

## Declinarea responsabilității

Dinbox aparține producătorului său. Dinbox Reborn este o modificare neoficială, pentru uz personal,
fără legătură cu producătorul și neaprobată de acesta; o folosești pe propriul risc. Aplicația nu
conține date de cont: fiecare se autentifică cu propriul cont.
