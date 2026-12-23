# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.13.0] - 2026-12-23

### Added
- My on-calls: calendar view toggle, showing your shifts in the same week layout as schedules.

## [0.12.1] - 2026-12-18

### Added
- Intervention tag: empty minutes, optional short comment and a 50-character limit.

### Fixed
- Intervention tags written as `Inter:`/`INTER:`, with a comment or without a duration are now
  recognised as yours, so Save replaces them instead of adding a duplicate.

## [0.12.0] - 2026-12-18

### Added
- Alert detail: set or remove your `inter:<minutes>:<email>` intervention tag; the email comes from
  the logged-in account.

## [0.11.1] - 2026-12-07

### Fixed
- A shift on a schedule that no routing rule reaches no longer counts as on call, so it no longer
  notifies every alert. If the routing rules cannot be loaded, shifts still notify as before.

## [0.11.0] - 2026-12-07

### Added
- Escalation-aware on-call. When you are on call on a schedule that is only reached at a later
  escalation step, new alerts stay silent; an alert notifies (bypassing Do Not Disturb) once it is
  escalated to you, i.e. still unacknowledged (or unclosed) after that step's delay. The delay is
  read from the team's routing rules and escalations and shown on the schedule card.
- Routing screen, from the On-call tab: the team's routing rules in order, with their conditions,
  time windows and escalation steps, highlighting where you are on call.

## [0.10.1] - 2026-11-30

### Fixed
- The overrides screen failed with "size must be less than or equal to 50".

## [0.10.0] - 2026-11-30

### Added
- On-call overrides. Tap a shift in a schedule to take it yourself in one tap (with Undo) or to
  pick someone else, and create overrides for any time range. Overrides show as striped shifts,
  and a new Overrides screen lists current and upcoming ones to edit or remove.
- Overrides only replace the rotation of the shift you tapped; schedules with several rotations
  get a Rotation field to choose one or all.

## [0.9.0] - 2026-11-27

### Changed
- The priority filter now also applies to the Acked and Closed tabs.

## [0.8.0] - 2026-11-27

### Added
- Priority filter for open alerts: the filter button in the alert list opens a P1 to P5 slider.
  The choice is remembered, and the list says how many lower-priority alerts are hidden.

### Changed
- Refreshed Material 3 look: indigo theme (no longer follows the wallpaper colours), softer
  priority badges, and cleaner alert rows and tabs.

## [0.7.0] - 2026-11-27

### Added
- Alert ringtone picker in settings, with a short preview of each sound.
- Alert notifications keep ringing until opened, acknowledged or dismissed (can be turned off).
- Minimum alarm volume for alerts while on call. The previous volume is
  restored once the alert is handled or the app is opened.
- "Test alert notification" button in settings.

### Changed
- Alerts are listed by creation date (most recent first) instead of by priority.
- The `@domain` part of email addresses is no longer displayed.
- The Override Do Not Disturb setting is gone: alerts ring through Do Not Disturb while you are
  on call and respect it otherwise.
- Alerts that bypass Do Not Disturb now ring on the alarm stream, so a low notification volume
  no longer hides them. Existing alert channel customisations are reset.

## [0.6.0] - 2026-11-25

### Added
- Setting to choose how far ahead your shifts are shown: 1, 3, 6 months or 1 year (default).
  It applies to My on-calls, the "You" line of each schedule and the calendar sync.

### Changed
- Release APKs are optimised builds, much smaller and faster. They are signed with the same key,
  so they install over previous versions.
- Smoother scrolling in the schedule week calendar.

## [0.5.0] - 2026-11-25

### Added
- "My on-calls" card on the on-call tab, opening your shifts for the next 6 months grouped by
  month, with shift and hour totals.
- Optional sync of your shifts to a "Jicrade on-call" calendar on the phone, kept up to date in
  the background (Settings).

### Fixed
- The schedule week view could miss Sunday shifts.

## [0.4.1] - 2026-11-25

### Fixed
- Long lists of people on call in a schedule card wrap instead of squeezing the last name.
- Two people could get nearly identical red colors; deep orange is replaced by amber.

## [0.4.0] - 2026-11-25

### Changed
- The schedule calendar shows one card per week with a row per day instead of an hourly grid.
  Each day is a 24h bar with the initials of who is on call; tap a slot to see the full name
  and hours. Weeks load as you scroll in either direction, and "Today" jumps back to the
  current week.

## [0.3.0] - 2026-11-25

### Added
- Week calendar per on-call schedule: who is on call when, with start and end hours and one
  color per person. Navigate to any past or future week with the arrows or by swiping; tap a
  shift for its details.

### Changed
- The on-call tab lists all schedules; tap one to open its calendar. Each person on call now and
  next shows their color. The text "Upcoming" list is replaced by the calendar.

## [0.2.0] - 2026-10-15

### Added
- Swipe horizontally between alert views (open, acknowledged, closed) in the alert list.

### Changed
- Team picker in settings uses Material 3 radio buttons in a wider dialog, opened from a
  navigation chevron instead of a "Change" text button.
- Notification permission and battery optimisation entries in settings are hidden once granted.
- App version is shown below the logout entry in settings.

### Fixed
- Double status bar padding at the top of screens.

## [0.1.0] - 2026-10-14

### Added
- Initial release of Jicrade, a mobile client for Jira Service Management Operations.
- Browse and manage on-call alerts (acknowledge, close, details).
- Notifications for new alerts and on-call shift tracking.

[0.13.0]: https://github.com/arnaudmorin/jicrade/compare/v0.12.1...v0.13.0
[0.12.1]: https://github.com/arnaudmorin/jicrade/compare/v0.12.0...v0.12.1
[0.12.0]: https://github.com/arnaudmorin/jicrade/compare/v0.11.1...v0.12.0
[0.11.1]: https://github.com/arnaudmorin/jicrade/compare/v0.11.0...v0.11.1
[0.11.0]: https://github.com/arnaudmorin/jicrade/compare/v0.10.1...v0.11.0
[0.10.1]: https://github.com/arnaudmorin/jicrade/compare/v0.10.0...v0.10.1
[0.10.0]: https://github.com/arnaudmorin/jicrade/compare/v0.9.0...v0.10.0
[0.9.0]: https://github.com/arnaudmorin/jicrade/compare/v0.8.0...v0.9.0
[0.8.0]: https://github.com/arnaudmorin/jicrade/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/arnaudmorin/jicrade/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/arnaudmorin/jicrade/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/arnaudmorin/jicrade/compare/v0.4.1...v0.5.0
[0.4.1]: https://github.com/arnaudmorin/jicrade/compare/v0.4.0...v0.4.1
[0.4.0]: https://github.com/arnaudmorin/jicrade/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/arnaudmorin/jicrade/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/arnaudmorin/jicrade/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/arnaudmorin/jicrade/releases/tag/v0.1.0
