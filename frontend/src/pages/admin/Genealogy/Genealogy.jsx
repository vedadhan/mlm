import { ArrowUp, House, Search } from 'lucide-react';
import { useState } from 'react';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import { SelectField } from '@/components/common/Form/Form';
import Loader from '@/components/common/Loader/Loader';
import BinaryTree from '@/components/team/BinaryTree/BinaryTree';
import { ROUTES } from '@/config/constants';
import useToast from '@/hooks/useToast';
// Same legend / toolbar look as the member genealogy page
import styles from '@/pages/member/Genealogy/Genealogy.module.scss';
import {
  queryState,
  useGetAdminTreeQuery,
  useGetTreeRootsQuery,
  useLazyGetAdminTreeQuery,
} from '@/store/api';

const DEPTH = 3;

// Member → Member Genealogy: browse the binary tree of any member in the company
export default function AdminGenealogy() {
  const toast = useToast();
  const roots = queryState(useGetTreeRootsQuery());
  // Until another member is chosen, the largest tree is shown
  const [chosen, setPath] = useState(null);
  const largest = roots.data?.[0]?.id;
  const path = chosen ?? (largest ? [largest] : []);
  const [query, setQuery] = useState('');
  const rootId = path.at(-1);
  const tree = queryState(useGetAdminTreeQuery({ rootId, depth: DEPTH }, { skip: !rootId }));
  const error = roots.error ?? tree.error;
  const [findTree] = useLazyGetAdminTreeQuery();

  const select = (id) => {
    if (id !== rootId) setPath([...path, id]);
  };

  const handleSearch = async (event) => {
    event.preventDefault();
    const id = query.trim().toUpperCase();
    if (!id) return;
    try {
      await findTree({ rootId: id, depth: 0 }).unwrap();
      setPath([id]);
      setQuery('');
    } catch (err) {
      toast.error(err.message);
    }
  };

  return (
    <Card
      title="Member genealogy"
      subtitle="Click a member to open their tree. Empty slots add a new member in that position."
      actions={
        <form className={styles.search} onSubmit={handleSearch}>
          <Search size={16} aria-hidden="true" />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search member ID"
            aria-label="Search member ID"
          />
        </form>
      }
    >
      <div className={styles.toolbar}>
        <SelectField
          aria-label="Top-level ID"
          value={path[0] ?? ''}
          onChange={(e) => setPath([e.target.value])}
          options={(roots.data ?? []).map((r) => ({
            value: r.id,
            label: `${r.id} — ${r.name} (${r.size} in team)`,
          }))}
        />
        <div className={styles.nav}>
          <Button
            size="sm"
            variant="ghost"
            icon={ArrowUp}
            disabled={path.length <= 1}
            onClick={() => setPath(path.slice(0, -1))}
          >
            Up one level
          </Button>
          <Button
            size="sm"
            variant="ghost"
            icon={House}
            disabled={path.length <= 1}
            onClick={() => setPath([path[0]])}
          >
            Back to top
          </Button>
        </div>
      </div>
      <div className={styles.legend}>
        <span>
          <i className={styles.active} aria-hidden="true" /> Active
        </span>
        <span>
          <i className={styles.inactive} aria-hidden="true" /> Inactive
        </span>
        <span>
          <i className={styles.empty} aria-hidden="true" /> Empty slot
        </span>
      </div>

      {path.length > 1 && <p className={styles.trail}>Viewing: {path.join(' → ')}</p>}

      {error ? (
        <EmptyState title="Could not load the tree" text={error.message} />
      ) : roots.data?.length === 0 ? (
        <EmptyState title="No members yet" />
      ) : !tree.data ? (
        <Loader />
      ) : (
        <BinaryTree tree={tree.data} depth={DEPTH} onSelect={select} addRoute={ROUTES.ADMIN_MEMBER_CREATE} />
      )}
    </Card>
  );
}
