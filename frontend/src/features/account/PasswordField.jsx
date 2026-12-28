import { Eye, EyeOff } from 'lucide-react';
import TextField from '../../components/ui/TextField.jsx';

export default function PasswordField({ visible, onVisibilityChange, ...props }) {
  const Icon = visible ? EyeOff : Eye;
  return (
    <TextField
      {...props}
      name="password" label="Password" type={visible ? 'text' : 'password'}
      autoCapitalize="none" spellCheck={false}
      endAction={
        <button
          type="button" disabled={props.readOnly} aria-label={visible ? 'Hide password' : 'Show password'}
          onClick={() => onVisibilityChange(!visible)}
          className="grid size-tap cursor-pointer place-items-center rounded-control text-muted hover:text-action focus-visible:outline-offset-[-4px]"
        >
          <Icon size={20} aria-hidden="true" />
        </button>
      }
    />
  );
}
