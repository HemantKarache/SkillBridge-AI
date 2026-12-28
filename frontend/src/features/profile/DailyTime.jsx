import Button from '../../components/ui/Button.jsx';
import TextField from '../../components/ui/TextField.jsx';

const presets = [30, 60, 90, 120];

export default function DailyTime({ daily, minutes, changeTime, error }) {
  return (
    <>
      <TextField
        id="minutes"
        label="Daily study time"
        unit="minutes"
        inputMode="numeric"
        value={daily}
        onChange={(event) => changeTime(event.target.value)}
        error={error}
      />
      <div
        className="mt-3 grid grid-cols-2 gap-1.5 min-[351px]:grid-cols-4 split:gap-2.25"
        role="group"
        aria-label="Quick study times"
      >
        {presets.map((value) => (
          <Button
            key={value}
            variant="secondary"
            className="px-0.75 text-[0.84rem] split:px-2 split:text-button"
            aria-pressed={minutes === value}
            onClick={() => changeTime(String(value))}
          >
            {value} min
          </Button>
        ))}
      </div>
    </>
  );
}
