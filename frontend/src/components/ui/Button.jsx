export default function Button({
  type = 'button',
  variant = 'primary',
  className = '',
  children,
  ...props
}) {
  const style = variant === 'secondary' ? 'button-secondary' : 'button-primary';

  return (
    <button {...props} type={type} className={`button ${style} ${className}`.trim()}>
      {children}
    </button>
  );
}
