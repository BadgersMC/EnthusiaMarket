# Shop history container contents

## Scope and design
Show buyers and sellers what a shulker box or bundle held at trade time. Group direct stacks by material and show counts per container. Keep the existing material key for ticker and website reporting. No custom names, nested inspection, enchantments or item data are copied.

## Implementation and review
Snapshot before asynchronous persistence. Migration V045 adds a nullable field. Rows without a summary keep the previous label. Outbox version 5 wraps the existing payload only when a summary exists. Drain new pending records before rolling back to older readers. Render two groups inline and up to 64 groups on hover.

## Local verification
Based on 7d587cd1. The bundle regression failed before the change because only the outer material was captured. Focused history, recording, SQL and archive tests passed (51 passed, 5 MariaDB tests skipped). The isolated command fixture now registers the guild bid argument required by the scanner. The shaded jar includes V045. No live database migration, deployment or client test performed.
