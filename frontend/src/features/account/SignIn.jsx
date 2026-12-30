import { useState } from 'react';
import { ArrowLeft, ArrowRight, LoaderCircle } from 'lucide-react';
import { Link } from 'react-router';
import Alert from '../../components/ui/Alert.jsx';
import Button from '../../components/ui/Button.jsx';
import TextField from '../../components/ui/TextField.jsx';
import PasswordField from './PasswordField.jsx';
import { emailError, emailKey } from './registration.js';

export default function SignIn({ session }) {
  const [errors, setErrors] = useState({});
  const [visible, setVisible] = useState(false);
  const busy = session.phase === 'signingIn';

  function edit(event) {
    const { name } = event.target;
    setErrors((current) => ({ ...current, [name]: undefined, form: undefined }));
  }

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    const { email, password } = event.currentTarget.elements;
    const invalid = {
      email: emailError(email.value),
      password: password.value ? undefined : 'Enter your password.',
    };
    setErrors(invalid);
    if (invalid.email || invalid.password) {
      (invalid.email ? email : password).focus();
      return;
    }

    setVisible(false);
    const message = await session.signIn({ email: emailKey(email.value), password: password.value });
    if (message) {
      setErrors({ form: message });
      password.focus();
      password.select();
    }
  }

  return (
    <>
      <form method="post" noValidate onSubmit={submit} aria-labelledby="login-heading">
        <h1 id="login-heading" tabIndex={-1}>Sign in</h1>
        {session.notice === 'signedOut' && (
          <Alert className="mt-2 text-sm font-bold">You’re signed out.</Alert>
        )}
        <p className="mt-2 text-pretty text-muted">Use the email and password you registered with.</p>
        <TextField
          name="email" label="Email address" type="email" autoComplete="username"
          autoCapitalize="none" spellCheck={false} placeholder="you@example.com"
          required readOnly={busy} onChange={edit} error={errors.email}
        />
        <PasswordField
          visible={visible} onVisibilityChange={setVisible} autoComplete="current-password"
          required readOnly={busy} onChange={edit} error={errors.password}
        />
        {errors.form && <Alert variant="error" className="mt-4 text-sm">{errors.form}</Alert>}
        <Button type="submit" disabled={busy} aria-live="polite" className="mt-6">
          {busy
            ? <><LoaderCircle size={18} aria-hidden="true" className="motion-safe:animate-spin" /> Signing in…</>
            : <>Sign in <ArrowRight size={18} aria-hidden="true" /></>}
        </Button>
      </form>
      <div className="text-center text-sm text-muted">
        <p>New to SkillBridge? <Link className="text-link" to="/register">Create account</Link></p>
        <Link className="text-link" to="/">
          <ArrowLeft size={16} aria-hidden="true" /> Explore as a guest
        </Link>
      </div>
    </>
  );
}
