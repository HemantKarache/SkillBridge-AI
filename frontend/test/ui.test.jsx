import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, test, vi } from 'vitest';
import Alert from '../src/components/ui/Alert.jsx';
import Button from '../src/components/ui/Button.jsx';
import Card from '../src/components/ui/Card.jsx';
import TextField from '../src/components/ui/TextField.jsx';

describe('Button', () => {
  test('activates with the keyboard without submitting its parent form by default', async () => {
    const user = userEvent.setup();
    const submit = vi.fn((event) => event.preventDefault());
    const select = vi.fn();
    render(
      <form onSubmit={submit}>
        <Button variant="secondary" onClick={select} aria-pressed={true}>90 min</Button>
      </form>,
    );

    await user.tab();
    expect(screen.getByRole('button', { name: '90 min', pressed: true })).toHaveFocus();
    await user.keyboard('{Enter}');
    expect(select).toHaveBeenCalledOnce();
    expect(submit).not.toHaveBeenCalled();
  });

  test('passes an explicit submit type and nested content to a native button', async () => {
    const user = userEvent.setup();
    const submit = vi.fn((event) => event.preventDefault());
    render(
      <form onSubmit={submit}>
        <Button type="submit"><span>Save profile</span></Button>
      </form>,
    );

    await user.click(screen.getByRole('button', { name: 'Save profile' }));
    expect(submit).toHaveBeenCalledOnce();
  });

  test.each(['primary', 'secondary'])('blocks clicks on a disabled %s action', async (variant) => {
    const user = userEvent.setup();
    const click = vi.fn();
    render(<Button variant={variant} onClick={click} disabled>Save</Button>);
    const button = screen.getByRole('button', { name: 'Save' });
    expect(button).toBeDisabled();
    await user.click(button);
    expect(click).not.toHaveBeenCalled();
  });
});

describe('TextField', () => {
  test('gives repeated fields unique IDs and focuses the correct input from its label', async () => {
    const user = userEvent.setup();
    render(
      <>
        <TextField label="First goal" unit="minutes" />
        <TextField label="Second goal" unit="hours" />
      </>,
    );

    const first = screen.getByLabelText('First goal');
    const second = screen.getByLabelText('Second goal');
    expect(first.id).toBeTruthy();
    expect(first.id).not.toBe(second.id);
    expect(first).toHaveAccessibleDescription('minutes');
    expect(second).toHaveAccessibleDescription('hours');
    await user.click(screen.getByText('Second goal'));
    expect(second).toHaveFocus();
  });

  test('preserves native input settings and a caller-provided ID', async () => {
    const user = userEvent.setup();
    render(<TextField id="name" label="Name" optional maxLength={3} autoComplete="name" />);
    const field = screen.getByRole('textbox', { name: 'Name (optional)' });
    expect(field).toHaveAttribute('id', 'name');
    expect(field).toHaveAttribute('autocomplete', 'name');
    expect(field).not.toHaveAttribute('aria-describedby');
    await user.type(field, 'Jane');
    expect(field).toHaveValue('Jan');
  });

  test('keeps external help and the unit when a validation error clears', () => {
    function Field({ error }) {
      return (
        <>
          <span id="help">Per day</span>
          <TextField label="Time" aria-describedby="help" unit="minutes" error={error} />
        </>
      );
    }

    const { rerender } = render(<Field error="Enter a number." />);
    const field = screen.getByLabelText('Time');
    expect(field).toBeInvalid();
    expect(field).toHaveAccessibleDescription('Per day minutes Enter a number.');
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a number.');

    rerender(<Field />);
    expect(field).toBeValid();
    expect(field).toHaveAccessibleDescription('Per day minutes');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});

describe('Alert and Card', () => {
  test.each(['success', 'warning'])('announces a %s message as a status', (variant) => {
    render(<Alert variant={variant}>Check your goal.</Alert>);
    expect(screen.getByRole('status')).toHaveTextContent('Check your goal.');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  test('keeps child controls and the live region attributes on a summary card', () => {
    render(
      <Card variant="summary" role="region" aria-label="Results" aria-live="polite">
        <Button>Review</Button>
      </Card>,
    );
    const card = screen.getByRole('region', { name: 'Results' });
    expect(card).toHaveAttribute('aria-live', 'polite');
    expect(card).toContainElement(screen.getByRole('button', { name: 'Review' }));
  });
});
