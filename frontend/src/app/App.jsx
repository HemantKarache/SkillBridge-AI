import bridge from '../assets/bridge.svg';
import Card from '../components/ui/Card.jsx';
import StudyWeek from '../features/profile/StudyWeek.jsx';

export default function App() {
  return (
    <main className="preview-page">
      <Card className="preview-card">
        <header className="welcome">
          <div className="flex items-center gap-2.25 text-[1.4rem] font-bold tracking-[-0.055em]">
            <img src="/mark.svg" width="38" height="38" alt="" />
            SkillBridge
            <span className="rounded-md bg-badge px-1.25 py-0.75 text-[0.8rem] tracking-normal text-action">
              AI
            </span>
          </div>
          <div className="relative z-1 mt-11.5 mb-5.5 hidden split:block">
            <p className="welcome-title">A study plan built around your time.</p>
            <p className="mt-4 max-w-[35ch] text-[1.05rem] text-banner-ink">
              Try different daily study times to see how much practice fits into a week.
            </p>
          </div>
          <img className="bridge" src={bridge} width="720" height="270" alt="" />
        </header>
        <StudyWeek />
      </Card>
    </main>
  );
}
