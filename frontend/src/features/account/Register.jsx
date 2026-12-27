import { useLayoutEffect, useRef, useState } from 'react';
import { ArrowLeft, ArrowRight, CircleCheck, Eye, EyeOff, LoaderCircle } from 'lucide-react';
import { Link } from 'react-router';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import TextField from '../../components/ui/TextField.jsx';
import { emailError, emailKey, passwordError } from './registration.js';

function AccountCreated() {
  const heading = useRef(null);

  useLayoutEffect(() => {
    document.title = 'Account created · SkillBridge AI';
    heading.current.focus();
  }, []);

  return (
    <>
      <CircleCheck size={42} className="text-success" aria-hidden="true" />
      <h1 ref={heading} tabIndex={-1}>Account created</h1>
      <p className="text-muted">
        Your student profile is ready. Sign-in isn’t available yet.
        You can explore the sample workspace as a guest.
      </p>
      <Link className="button button-primary" to="/">
        Explore as a guest <ArrowRight size={18} aria-hidden="true" />
      </Link>
    </>
  );
}

function registrationErrors(code) {
  switch (code) {
    case 'INVALID_EMAIL':
      return { email: 'Check the spelling and format of your email address.' };
    case 'INVALID_PASSWORD':
      return { password: 'Choose a different password with 15–128 characters.' };
    case 'REGISTRATION_CONFLICT':
      return { email: 'We couldn’t create an account with this address. Check it or use another email.' };
    case 'INVALID_CSRF_TOKEN':
      return { form: 'Your session changed. Submit the form again to refresh it.' };
    case 'SESSION_BUSY':
      return { form: 'A session change is in progress. Please wait and try again.' };
    case 'INVALID_REQUEST':
      return { form: 'Check your email and password and submit the form again.' };
    default:
      return { form: 'We couldn’t confirm registration. Your account may already exist. Check your connection before trying again.' };
  }
}

export default function Register({ api }) {
  const [errors, setErrors] = useState({});
  const [visible, setVisible] = useState(false);
  const [phase, setPhase] = useState('editing');
  const busy = phase === 'sending';

  function validateField(event) {
    const { name, value } = event.target;
    const message = name === 'email' ? emailError(value) : passwordError(value);
    const changed = event.type === 'change';
    setErrors((current) => ({ ...current, [name]: message, form: changed ? undefined : current.form }));
  }

  function field(name) {
    return {
      name, required: true, readOnly: busy, error: errors[name],
      onBlur(event) {
        if (!(name in errors) && event.relatedTarget?.type !== 'submit') validateField(event);
      },
      onChange(event) {
        if (name in errors || errors.form) validateField(event);
      },
    };
  }

  async function submit(event) {
    event.preventDefault();
    if (busy) return;

    // Keep credentials in the form, separate from the app's guest draft.
    const { email, password } = event.currentTarget.elements;
    const invalid = { email: emailError(email.value), password: passwordError(password.value) };
    setErrors(invalid);
    if (invalid.email || invalid.password) {
      (invalid.email ? email : password).focus();
      return;
    }

    setVisible(false);
    setPhase('sending');
    try {
      await api.register({ email: emailKey(email.value), password: password.value });
      setPhase('created');
    } catch (error) {
      const next = registrationErrors(error.code);
      setPhase('editing');
      setErrors(next);
      if (next.email) email.focus();
      if (next.password) password.focus();
    }
  }

  if (phase === 'created') return <AccountCreated />;

  const VisibilityIcon = visible ? EyeOff : Eye;
  return (
    <>
      <form method="post" noValidate onSubmit={submit} aria-labelledby="register-heading">
        <h1 id="register-heading" tabIndex={-1}>Create account</h1>
        <p className="mt-2 text-pretty text-muted">
          We’ll save your new student profile. Sign-in is coming soon.
        </p>
        <TextField
          {...field('email')} label="Email address" type="email" autoComplete="username"
          autoCapitalize="none" spellCheck={false} placeholder="you@example.com"
        />
        <TextField
          {...field('password')} label="Password" type={visible ? 'text' : 'password'}
          autoComplete="new-password" autoCapitalize="none" spellCheck={false}
          aria-describedby="password-hint"
          endAction={
            <button
              type="button" disabled={busy} aria-label={visible ? 'Hide password' : 'Show password'}
              onClick={() => setVisible(!visible)}
              className="grid size-tap cursor-pointer place-items-center rounded-control text-muted hover:text-action focus-visible:outline-offset-[-4px]"
            >
              <VisibilityIcon size={20} aria-hidden="true" />
            </button>
          }
        />
        <p id="password-hint" className="mt-2 text-sm text-muted">Use 15–128 characters. Spaces count.</p>
        {errors.form && <Alert variant="error" className="mt-4 text-sm">{errors.form}</Alert>}
        <Button type="submit" disabled={busy} aria-live="polite" className="mt-6">
          {busy
            ? <><LoaderCircle size={18} aria-hidden="true" className="motion-safe:animate-spin" /> Creating account…</>
            : <>Create account <ArrowRight size={18} aria-hidden="true" /></>}
        </Button>
      </form>
      <Link className="text-link self-center text-sm" to="/">
        <ArrowLeft size={16} aria-hidden="true" /> Explore as a guest
      </Link>
    </>
  );
}
