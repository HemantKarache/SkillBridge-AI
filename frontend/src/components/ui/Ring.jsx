export default function Ring({ percent, green = false }) {
  return (
    <div className={green ? 'ring-plot green' : 'ring-plot'}>
      <svg viewBox="0 0 100 100" aria-hidden="true">
        <circle cx="50" cy="50" r="45" />
        {percent > 0 && <circle cx="50" cy="50" r="45" pathLength="100" strokeDasharray={percent + ' 100'} />}
      </svg>
      <strong>{percent}%</strong>
    </div>
  );
}
