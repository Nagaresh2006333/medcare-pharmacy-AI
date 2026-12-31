const STATUS_STYLES = {
  PLACED: 'bg-primary-subtle text-primary-emphasis',
  CONFIRMED: 'bg-info-subtle text-info-emphasis',
  PACKED: 'bg-warning-subtle text-warning-emphasis',
  SHIPPED: 'bg-secondary-subtle text-secondary-emphasis',
  OUT_FOR_DELIVERY: 'bg-warning text-dark',
  DELIVERED: 'bg-success-subtle text-success-emphasis',
  CANCELLED: 'bg-danger-subtle text-danger-emphasis',
};

export default function StatusBadge({ status }) {
  const cls = STATUS_STYLES[status] || 'bg-light text-dark';
  return (
    <span className={`badge rounded-pill fw-semibold px-2 py-1 ${cls}`}>
      {String(status || 'UNKNOWN').replaceAll('_', ' ')}
    </span>
  );
}
