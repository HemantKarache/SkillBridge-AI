# SkillBridge AI

SkillBridge AI helps students turn a software job description into a daily interview preparation plan. It compares the role's requirements with a student's skills, suggests what to practise next and shows what still fits after a missed study day.

**Current stage · Interactive prototype.** The demo runs in a browser with sample data. The React application, Spring Boot API and persistent accounts are planned.

![Desktop overview and phone study plan for a Java full-stack internship, showing two completed exercises and three matched skills](docs/design/SkillBridge-AI-Workspace.png)

## Try the prototype

Download the [standalone HTML file](docs/design/SkillBridge-AI-UI-Prototype.html) and open it in your browser. If you have a local copy of the repository, open the file directly from `docs/design/`. No installation, account or API key is needed. Reloading resets the demo.

1. **Complete an exercise.** Open **Handle an unknown skill** and select **Mark complete**. Progress rises from 2 of 5 exercises to 3 of 5. Skill coverage stays at 3 of 6 because only the student can add skills to their profile.
2. **Update the profile.** Add `React.js` in **My profile**, save and open **Skill gaps**. The job lists React, so the alias counts as a match. Coverage rises to 4 of 6 (67%).
3. **Miss a day.** Reload and choose **Try a missed day**. On a phone, open **Demo** first. Three hours of practice remain, but only two hours fit. Preview a 180-minute limit, then cancel to keep the original schedule.

Coverage measures overlap with confirmed required skills. Preferred skills appear separately. The percentage says nothing about proficiency or hiring odds.

## Planned first release

| Milestone | What a student will be able to do |
| --- | --- |
| V1 · Profile | Sign in and return to saved skills, a target role, a deadline and a daily study budget. |
| V2 · Comparison | Paste one job description, correct suggested skills and confirm which are required or preferred. |
| V3 · Study plan | Schedule prerequisites first, track completed work and approve a revised plan after missing a session. |

The first release will use a reviewed skill catalogue and scheduling rules that work without a paid AI service. Résumé analysis and AI mock interviews are later goals.

## Technical design

The planned React 19 and Tailwind CSS frontend will call a Java 21 Spring Boot API. The backend will group features into modules within one application. Spring Data JPA and Hibernate will store confirmed changes in MySQL 8.4. When a student approves a new deadline and schedule, the backend will save both in one transaction.

| Design question | Read more |
| --- | --- |
| Who is this for, and what counts as success? | [Project brief](docs/SkillBridge-AI-Project-Brief.md) |
| How will the workflows be tested? | [Requirements and acceptance criteria](docs/SkillBridge-AI-SRS.md) |
| How do the screens behave? | [Interface walkthrough](docs/design/SkillBridge-AI-UI-UX-Design.md) |
| Which module owns each decision? | [System architecture](docs/SkillBridge-AI-System-Architecture.md) |
| How does rescheduling preserve completed work? | [Database design](docs/SkillBridge-AI-Database-Design.md) · [Entity–relationship diagram](docs/SkillBridge-AI-ER-Diagram.png) |
