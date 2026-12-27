# SkillBridge AI frontend

This React 19 preview converts a daily time budget into seven days of practice. It runs independently of Spring Boot and MySQL. Entries stay in memory until you reset or reload the page. Copying a goal writes the summary to your clipboard.

## Run locally

Use Node.js 20.19+ on the 20.x line or Node.js 22.12+ and npm. From the repository root, run the following commands.

```sh
cd frontend
npm ci
npm test
npm run build
npm run dev
```

Open [the development server](http://127.0.0.1:5173/). Stop it with **Ctrl+C**. To inspect the production build in `dist/`, run `npm run preview` and open [the preview server](http://127.0.0.1:4173/).

## Check the interaction

1. Enter **Java Developer** and choose **90 min**. The weekly total should read **10 hours 30 min**.
2. Choose **Copy study goal** and paste the text into a note. If copying is unavailable, the page displays a warning. Tab to the read-only text box to select the summary and copy it manually.
3. Enter **0**. The preview should show a validation message and disable copying.
4. Choose **Reset**. The role should clear and the weekly total should return to **7 hours**.

## Design system

The [Vite plugin](vite.config.js) compiles Tailwind CSS 4 when you run the development server or build the app. [styles.css](src/styles.css) loads the theme, shared controls, page layout and local fonts. The existing npm commands handle the full build.

- [theme.css](src/styles/theme.css) names the colours, type sizes, spacing, corners, shadow and breakpoints from the [visual guide](../docs/design/SkillBridge-AI-UI-UX-Design.md). For example, `--color-action` supplies the blue used by `bg-action`, `text-action` and `border-action`.
- [controls.css](src/styles/controls.css) styles the shared buttons and fields. State styles follow `disabled`, `aria-invalid` and `aria-pressed` on the controls.
- [App.css](src/app/App.css) positions the preview and bridge. Keep layout rules for individual screens with those screens. Use complete utility names in JSX so Tailwind can find them at build time.

### Check the layout

Resize the browser at its default zoom. The phone layout applies first. Each prefix below adds styles from that width upwards.

| Width | What to check |
| --- | --- |
| 320–350 px | The four time buttons form two rows. The form fits without horizontal scrolling. |
| 351–400 px | All four time buttons fit on one row. |
| 401–800 px | The `card:` styles add a border and shadow. The illustration stays hidden. |
| 801 px and above | The `split:` styles show the bridge beside the form. |

Tab through the fields and buttons. Each focused control should have a visible outline. Select **90 min** with the keyboard and confirm the selection and total change together. Enter **0** and check that the field shows a red border and an error message. Copying should be disabled until the value is valid.

## Reusable components

The preview uses the same components that a form on another screen can import. The parent keeps the input values, decides what is valid and handles submission. The shared components render the controls and connect them to that state.

| Component | How to use it |
| --- | --- |
| [Button](src/components/ui/Button.jsx) | Choose `primary` or `secondary`. The default type is `button`, so a time preset can never submit a form by accident. Set `type="submit"` or `type="reset"` for those actions. |
| [TextField](src/components/ui/TextField.jsx) | Supply a visible `label` and native input props. Add `optional` for an optional label, `unit` for a short suffix, and `error` for a validation message. The field links its label, unit, external help and error using a supplied or generated ID. |
| [Alert](src/components/ui/Alert.jsx) | Use `success` or `warning` for status messages. Use `error` for an error to announce immediately. |
| [Card](src/components/ui/Card.jsx) | Use the default surface for a page panel or `variant="summary"` for a highlighted value. The caller provides the layout and content. |

In the reset action, `type` and `variant` are props. The text between the tags is the button's `children`. The form's `onReset` handler restores the defaults.

```jsx
<Button type="reset" variant="secondary">Reset</Button>
```

## Run the tests

Run `npm test` from `frontend/` for the whole suite. To run only the preview tests, use `npm test -- test/StudyWeek.test.jsx`.

- [Shared control tests](test/ui.test.jsx) check keyboard activation, field labels, error descriptions, disabled buttons and messages.
- [Preview tests](test/StudyWeek.test.jsx) exercise the form with Vitest and React Testing Library in jsdom. A simulated clipboard covers success, permission denial and delayed completion without changing your clipboard.
- [Study time tests](test/studyTime.test.js) cover the calculations and validation rules.

The tests run without Spring Boot or MySQL. For responsive styling and real browser permissions, also use the manual checks above.

## Follow the code

- [main.jsx](src/main.jsx) mounts [App](src/app/App.jsx) in the HTML page.
- [StudyWeek](src/features/profile/StudyWeek.jsx) stores the form values in React state. It passes the validated minutes to `WeekTotal` as a prop. The total is calculated during rendering.
- [studyTime.js](src/features/profile/studyTime.js) handles input validation, durations and copy text.

The bridge and logo come from the [SkillBridge AI prototype](../docs/design/SkillBridge-AI-UI-Prototype.html). DM Sans is served locally under the [SIL Open Font License](public/fonts/OFL.txt).
