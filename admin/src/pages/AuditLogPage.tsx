import React, { useMemo, useState } from "react";
import { ScrollText, Search, ShieldCheck } from "lucide-react";
import { formatDateTimeEs } from "../lib/adminAnalytics";
import { AdminSnapshot } from "../types/admin";

interface AuditLogPageProps {
  snapshot: AdminSnapshot;
}

export const AuditLogPage: React.FC<AuditLogPageProps> = ({ snapshot }) => {
  const [resourceFilter, setResourceFilter] = useState("ALL");
  const [search, setSearch] = useState("");

  const resourceTypes = useMemo(() => {
    const set = new Set<string>();
    for (const log of snapshot.auditLogs) {
      if (log.resourceType) set.add(log.resourceType);
    }
    return Array.from(set).sort();
  }, [snapshot.auditLogs]);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return snapshot.auditLogs.filter((log) => {
      if (resourceFilter !== "ALL" && log.resourceType !== resourceFilter) return false;
      if (q) {
        const hay = `${log.action} ${log.actorId} ${log.resourceType} ${
          log.resourceId
        } ${JSON.stringify(log.metadata)}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [snapshot.auditLogs, resourceFilter, search]);

  return (
    <div className="card">
      <div className="card-header">
        <div>
          <h2 className="card-title">
            <ScrollText size={17} color="var(--gold)" />
            Bitácora inmutable de auditoría ({filtered.length})
          </h2>
          <p className="card-subtitle">
            Escritura exclusiva desde Cloud Functions v2 (bloqueada a clientes en
            firestore.rules)
          </p>
        </div>
        <span className="badge badge-emerald">
          <ShieldCheck size={13} /> Solo lectura · Inmutable
        </span>
      </div>

      <div className="toolbar" style={{ marginBottom: 16 }}>
        <div className="filter-group">
          <select
            className="select"
            aria-label="Filtrar tipo de recurso"
            value={resourceFilter}
            onChange={(e) => setResourceFilter(e.target.value)}
          >
            <option value="ALL">Todos los recursos</option>
            {resourceTypes.map((r) => (
              <option key={r} value={r}>
                {r}
              </option>
            ))}
          </select>
        </div>

        <div className="search-box">
          <Search size={15} />
          <input
            className="input"
            placeholder="Filtrar acción, actor o ID de recurso…"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </div>
      </div>

      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Fecha</th>
              <th>Acción</th>
              <th>Actor</th>
              <th>Recurso</th>
              <th>Metadatos registrados</th>
            </tr>
          </thead>
          <tbody>
            {filtered.length === 0 ? (
              <tr>
                <td colSpan={5}>
                  <div className="empty-state">
                    No existen registros de auditoría para este filtro.
                  </div>
                </td>
              </tr>
            ) : (
              filtered.map((log) => (
                <tr key={log.id}>
                  <td style={{ fontSize: 12, whiteSpace: "nowrap" }}>
                    {formatDateTimeEs(log.timestampMs)}
                  </td>
                  <td className="mono" style={{ color: "var(--gold)", fontWeight: 700 }}>
                    {log.action}
                  </td>
                  <td>
                    <span className="badge badge-muted" style={{ marginRight: 6 }}>
                      {log.actorRole}
                    </span>
                    <span className="mono" style={{ color: "var(--text-secondary)" }}>
                      {log.actorId.slice(0, 14)}
                    </span>
                  </td>
                  <td>
                    <span style={{ fontWeight: 600 }}>{log.resourceType}</span> ·{" "}
                    <span className="mono">{log.resourceId.slice(0, 16)}</span>
                  </td>
                  <td className="mono" style={{ color: "var(--text-secondary)", maxWidth: 340 }}>
                    {Object.keys(log.metadata).length > 0
                      ? JSON.stringify(log.metadata)
                      : "—"}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
};
