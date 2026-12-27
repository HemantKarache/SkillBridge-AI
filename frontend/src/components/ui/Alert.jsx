const styles = {
  success: 'text-success',
  warning: 'rounded-control bg-warning-soft px-3 py-2 text-warning',
  error: 'text-error',
};

export default function Alert({ variant = 'success', children, className = '', ...props }) {
  return (
    <div
      {...props}
      role={variant === 'error' ? 'alert' : 'status'}
      className={`${styles[variant]} ${className}`.trim()}
    >
      {children}
    </div>
  );
}
