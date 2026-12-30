# Design system

Code: `app/src/main/kotlin/com/stepwise/app/design`. A screen uses these and never writes its own color.

- Font: Golos Text, 400 to 700.
- Light: ink `#15211D`, secondary `#53605B`, line `#E1E6E3`, background `#EEF1EF`, surface `#FFFFFF`, accent `#0B6B57`, soft
  `#DCEBE6`, warning `#A13F0C`, warning soft `#FBE8DC`.
- Dark: ink `#F1F1F1`, secondary `#B0B0B3`, line `#383839`, background `#121212`, surface `#1E1E1F`, accent `#5CC7AE`, soft
  `#23332F`, warning `#F2A477`, warning soft `#3A241A`.
- Text sizes: title 30, page title 19, deed 17, body 16, caption 14 and 15, tab 12.
- Card radius 18, button 16 with height 52, touch target at least 44, row at least 54, bottom panel 80.
- Everything that opens, opens in place (`Fold`): 220 ms.
- Text grows with the phone's font setting; rows grow with it and never cut a name without another way to read it.
