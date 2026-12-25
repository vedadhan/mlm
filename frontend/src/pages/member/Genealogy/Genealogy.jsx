import { ArrowUp, House, Search } from 'lucide-react';
import { useState } from 'react';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import BinaryTree from '@/components/team/BinaryTree/BinaryTree';
import useAuth from '@/hooks/useAuth';
import useToast from '@/hooks/useToast';
import { queryState, useGetTreeQuery, useLazyGetDownlineQuery } from '@/store/api';

import styles from './Genealogy.module.scss';

const DEPTH = 3;

export default function Genealogy() {
  const { user } = useAuth();
  const toast = useToast();
  // Breadcrumb of roots so members can step back up after drilling down
  const [path, setPath] = useState([user.id]);
  const [query, setQuery] = useState('');
  const rootId = path.at(-1);
  const { data: tree, loading, error } = queryState(useGetTreeQuery({ rootId, depth: DEPTH }));
  const [getDownline] = useLazyGetDownlineQuery();

  const select = (id) => {
    if (id !== rootId) setPath((p) => [...p, id]);
  };

  // Only members inside your own downline can be searched
  const handleSearch = async (event) => {
    event.preventDefault();
    const id = query.trim().toUpperCase();
    if (!id) return;
    const downline = await getDownline({ memberId: user.id, side: 'all' }, true).unwrap();
    if (id === user.id || downline.some((m) => m.id === id)) {
      setPath([user.id, ...(id === user.id ? [] : [id])]);
      setQuery('');
    } else {
      toast.error(`${id} is not in your downline`);
    }
  };

  return (
    <Card
      title="Genealogy tree"
      subtitle="Select a member to view their tree. Hover over a member, or tap the top one, to see left/right counts and BV."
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
        <div className={styles.nav}>
          <Button
            size="sm"
            variant="ghost"
            icon={ArrowUp}
            disabled={path.length === 1}
            onClick={() => setPath((p) => p.slice(0, -1))}
          >
            Up one level
          </Button>
          <Button
            size="sm"
            variant="ghost"
            icon={House}
            disabled={path.length === 1}
            onClick={() => setPath([user.id])}
          >
            My tree
          </Button>
        </div>
      </div>

      {path.length > 1 && <p className={styles.trail}>Viewing: {path.join(' → ')}</p>}

      {loading ? (
        <Loader />
      ) : error ? (
        <EmptyState title="Could not load the tree" text={error.message} />
      ) : (
        <BinaryTree tree={tree} depth={DEPTH} onSelect={select} />
      )}
    </Card>
  );
}
