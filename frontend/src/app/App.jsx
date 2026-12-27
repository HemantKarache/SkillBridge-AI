import bridge from '../assets/bridge.svg';
import StudyWeek from '../features/profile/StudyWeek.jsx';

export default function App() {
  return (
    <main className="workspace">
      <header className="welcome">
        <div className="brand">
          <img src="/mark.svg" width="38" height="38" alt="" />
          SkillBridge <span>AI</span>
        </div>
        <div className="intro">
          <p className="headline">A study plan built around your time.</p>
          <p>Try different daily study times to see how much practice fits into a week.</p>
        </div>
        <img className="bridge" src={bridge} width="720" height="270" alt="" />
      </header>
      <StudyWeek />
    </main>
  );
}
