import { Button } from './Button';
import './Table.css';

export function Table({
  columns = [],
  rows = [],
  rowKey = (row, idx) => row.id || idx,
  pagination = null,
}) {
  return (
    <div className="table-card">
      <div className="table-scroll">
        <table className="hrm-table">
          <thead>
            <tr>
              {columns.map((col) => (
                <th key={col.key} style={col.width ? { width: col.width } : undefined}>
                  {col.label}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row, idx) => (
              <tr key={rowKey(row, idx)}>
                {columns.map((col) => (
                  <td key={col.key} data-label={col.label}>
                    {col.render ? col.render(row) : (row[col.key] ?? '—')}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {pagination && pagination.totalPages > 1 && (
        <div className="table-pagination">
          <span>
            Trang {pagination.page + 1} / {pagination.totalPages} ({pagination.totalElements} bản ghi)
          </span>
          <div className="row-actions">
            <Button
              variant="secondary"
              size="sm"
              disabled={pagination.page <= 0}
              onClick={() => pagination.onPageChange(pagination.page - 1)}
            >
              Trước
            </Button>
            <Button
              variant="secondary"
              size="sm"
              disabled={pagination.page + 1 >= pagination.totalPages}
              onClick={() => pagination.onPageChange(pagination.page + 1)}
            >
              Sau
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
