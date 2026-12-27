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
2. Choose **Copy study goal** and paste the text into a note. If the browser blocks copying, a text box lets you select and copy the summary yourself.
3. Enter **0**. The preview should show a validation message and disable copying.
4. Choose **Reset**. The role should clear and the weekly total should return to **7 hours**.

## Follow the code

- [main.jsx](src/main.jsx) mounts [App](src/app/App.jsx) in the HTML page.
- [StudyWeek](src/features/profile/StudyWeek.jsx) stores the form values in React state. It passes the validated minutes to `WeekTotal` as a prop. The total is calculated during rendering.
- [studyTime.js](src/features/profile/studyTime.js) handles input validation, durations and copy text. [The unit tests](test/studyTime.test.js) use the Node.js test runner.

The bridge and logo come from the [SkillBridge AI prototype](../docs/design/SkillBridge-AI-UI-Prototype.html). DM Sans is served locally under the [SIL Open Font License](public/fonts/OFL.txt).
