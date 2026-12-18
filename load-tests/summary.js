function exportGroup(group) {
  return {
    name: group.name,
    path: group.path,
    id: group.id,
    groups: Object.fromEntries(Object.values(group.groups).map((child) => [child.name, exportGroup(child)])),
    checks: Object.fromEntries(Object.values(group.checks).map(({ name, path, id, passes, fails }) =>
      [name, { name, path, id, passes, fails }])),
  };
}

// Keep the historic flat metric format without exporting setup_data or response bodies.
export function safeSummary(data) {
  const metrics = Object.fromEntries(Object.entries(data.metrics).map(([name, metric]) => {
    const values = { ...metric.values };
    if (metric.type === 'rate') {
      values.value = values.rate;
      delete values.rate;
    }
    if (metric.thresholds) {
      // In the older summary-export format a true threshold value indicates a breach.
      values.thresholds = Object.fromEntries(Object.entries(metric.thresholds).map(([expression, result]) =>
        [expression, !result.ok]));
    }
    return [name, values];
  }));
  return { root_group: exportGroup(data.root_group), metrics };
}

export function summaryOutputs(data, outputPath) {
  const summary = safeSummary(data);
  const lines = Object.entries(summary.metrics).map(([name, values]) => `${name}: ${JSON.stringify(values)}`);
  const outputs = { stdout: lines.join('\n') + '\n' };
  if (outputPath) outputs[outputPath] = JSON.stringify(summary, null, 4) + '\n';
  return outputs;
}
