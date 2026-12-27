const styles = {
  surface: 'bg-surface card:rounded-card card:border card:border-divider card:shadow-card',
  summary: 'rounded-panel bg-summary',
};

export default function Card({ variant = 'surface', className = '', children, ...props }) {
  return (
    <div {...props} className={`${styles[variant]} ${className}`.trim()}>
      {children}
    </div>
  );
}
