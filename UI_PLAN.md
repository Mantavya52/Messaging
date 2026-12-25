# Messaging App – UI Development Plan

Status: analysis only. No screen code has been added or changed.

## 1. Existing project (inspected)

| Item | Finding |
|---|---|
| Package | `com.example.messaging` (Java 11, ViewBinding on) |
| Gradle | AGP 9.5.3, compileSdk/targetSdk 37, minSdk 26 |
| Dependencies | appcompat, material 1.14, constraintlayout, activity-ktx (RecyclerView/CardView come transitively via material) |
| Packages | root (Activities), `adapter`, `model`, `helper`, `data`, `receiver`, `service` |
| Screens done | Splash, Language, Permission (default SMS), AfterCallPermission, Main (Home list) |
| Reusable | `EdgeToEdgeInsetsHelper`, `AppPreferences`, `item_conversation.xml`, `ConversationAdapter`, `selector_primary_tint`, text styles, divider/button styles, avatar shape overlay |
| Design system | `colors.xml` (+night), `dimens.xml` (Figma px / 3 = dp), `styles.xml`, `themes.xml`, `strings.xml` already exist |

### Conflicts with the UI-first rules (decision needed)
These already exist in the code and go against the "no SMS / no permissions" restrictions:
- `data/SmsRepository.java` reads the real SMS provider and contacts.
- Manifest declares READ_SMS, SEND_SMS, RECEIVE_SMS, RECEIVE_MMS, RECEIVE_WAP_PUSH, READ_CONTACTS, READ_PHONE_STATE, POST_NOTIFICATIONS.
- `receiver/SmsDeliverReceiver`, `receiver/MmsDeliverReceiver`, `service/HeadlessSmsSendService`.
- `MainActivity` requests READ_SMS and loads real conversations.

Proposal: leave them untouched for now (not my code to remove), but all NEW screens use mock data only and never call these. Before the SMS phase, or sooner if you want, swap `MainActivity` to a `MockData` source.

## 2. Figma screens found (frame `UI_Page` x ~30, `Home_sc`, `Permission_sc`, etc.)

Seen so far:
1. Splash, Language, Permission x2, Home (done)
2. Home – swipe-to-archive / swipe-to-delete rows
3. Home – overflow menu (Archived, Schedule SMS, Starred, Backup & Restore, Blocked, Mark all as read, Recycle bin, Settings)
4. Home – multi-select ("03 selected", bottom bar Archived / Delete / Menu; menu: Pin to top, Mark as read, Block, Mute)
5. Dialogs: Archive Conversation, Move to bin (permanent-delete checkbox), Block Numbers (also delete conversation)
6. Search (inline) and search results (Conversations + Contacts sections, keyboard open)
7. Archived (empty, list, multi-select with Unarchive/Delete)
8. Chat detail (header with avatar/name/call/info, date chips, bubbles, failed/scheduled states, context menu Send now/Copy/Edit/Delete, "Contact is blocked – Unblock", composer)
9. Blocked hub (Blocked numbers / Blocked messages), Blocked numbers (empty + list), Blocked messages (list, multi-select Unblock/Delete)
10. Backup & Restore
11. Recycle bin (empty, list, "Empty" menu, empty-confirm dialog, multi-select Restore/Delete)
12. New Conversation, SIM selector (`SIM_1`) frames exist

Not yet inspected in detail (will check per screen before building): Starred, Schedule Messages, Settings, Theme mode, Font size, Swipe actions, After-call screen, Details/contact info, New Conversation, SIM picker. The Figma file is view-only for me (not signed in), so I will read exact spacing from the canvas per screen and compare with your existing dimens.

## 3. Package structure (additive, no moves)

```
com.example.messaging
 ├─ (existing Activities stay at root to keep manifest valid)
 ├─ adapter/      ConversationAdapter, LanguageAdapter, + MessageAdapter, BlockedNumberAdapter, ContactAdapter ...
 ├─ model/        ConversationItem, LanguageItem, + MessageItem, ContactItem
 ├─ helper/       EdgeToEdgeInsetsHelper, AppPreferences, + MockData, SelectionHelper
 ├─ ui/           reusable views/dialog helpers (ConfirmDialog, PopupMenu helper, EmptyStateView)
 └─ data/, receiver/, service/  (existing, untouched)
```
New Activities keep to the existing pattern (one Activity per screen, ViewBinding). Fragments only if a screen really needs them (none planned).

## 4. Design system gaps to add (only when a screen needs them)
- strings for each new screen, new dimens for bubble/dialog/menu sizes, a `Widget.Messaging.Dialog` style, `bg_bubble_*` drawables, night-mode values mirrored.
- No new dependencies planned.

## 5. Proposed build order (one screen per approval)
1. Overflow menu + Home multi-select mode + dialogs (Archive / Bin / Block)  – extends existing Home
2. Search screen
3. Archived
4. Chat detail (bubbles, composer, context menu)
5. New Conversation (+ SIM picker)
6. Blocked hub, Blocked numbers, Blocked messages
7. Recycle bin
8. Starred, Schedule Messages
9. Backup & Restore
10. Settings (+ Theme, Font size, Swipe actions, After-call)
