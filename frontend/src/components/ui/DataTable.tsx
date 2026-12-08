'use client';

import React, { useState } from 'react';

interface Column {
  key: string;
  header: string;
  render?: (row: any) => React.ReactNode;
}

interface DataTableProps {
  data: any[];
  columns: Column[];
  actions?: (row: any) => React.ReactNode;
  onRowClick?: (row: any) => void;
}

export const DataTable: React.FC<DataTableProps> = ({ data, columns, actions, onRowClick }) => {
  const [hovered, setHovered] = useState<number | null>(null);
  const clickable = !!onRowClick;

  return (
    <div style={{
      width: '100%',
      overflowX: 'auto',
      backgroundColor: 'var(--color-surface)',
      border: '1px solid var(--color-border)',
      borderRadius: '12px'
    }}>
      <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
        <thead>
          <tr style={{ borderBottom: '1px solid var(--color-border)' }}>
            {columns.map((col) => (
              <th key={col.key} style={{
                padding: '16px 24px',
                fontSize: '13px',
                fontWeight: 600,
                color: 'var(--color-text-muted)',
                textTransform: 'uppercase',
                letterSpacing: '0.05em'
              }}>
                {col.header}
              </th>
            ))}
            {actions && <th style={{ padding: '16px 24px' }}></th>}
          </tr>
        </thead>
        <tbody>
          {data.map((row, rowIndex) => (
            <tr
              key={rowIndex}
              onClick={clickable ? () => onRowClick!(row) : undefined}
              onKeyDown={clickable ? (e) => { if (e.key === 'Enter') onRowClick!(row); } : undefined}
              onMouseEnter={clickable ? () => setHovered(rowIndex) : undefined}
              onMouseLeave={clickable ? () => setHovered(null) : undefined}
              tabIndex={clickable ? 0 : undefined}
              style={{
                borderBottom: rowIndex === data.length - 1 ? 'none' : '1px solid var(--color-border)',
                transition: 'background-color 0.2s ease',
                cursor: clickable ? 'pointer' : 'default',
                backgroundColor: clickable && hovered === rowIndex ? 'rgba(255,255,255,0.04)' : 'transparent',
              }}
            >
              {columns.map((col) => (
                <td key={col.key} style={{ padding: '16px 24px', fontSize: '14px', color: 'var(--color-text)' }}>
                  {col.render ? col.render(row) : (row as any)[col.key]}
                </td>
              ))}
              {actions && (
                <td
                  style={{ padding: '16px 24px', textAlign: 'right' }}
                  onClick={(e) => e.stopPropagation()}   // buttons here don't trigger the row click
                >
                  {actions(row)}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
};