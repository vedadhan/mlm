import { UserPlus, UserRound } from 'lucide-react';
import { Link } from 'react-router';

import { ROUTES } from '@/config/constants';
import { rankByLevel } from '@/mocks/company';
import cx from '@/utils/cx';
import { formatDate, formatNumber } from '@/utils/format';

import styles from './BinaryTree.module.scss';

function EmptySlot({ parentId, position, addRoute }) {
  return (
    <Link
      to={`${addRoute}?sponsor=${parentId}&position=${position}`}
      className={cx(styles.node, styles.empty)}
      title={`Register a new member on the ${position} of ${parentId}`}
    >
      <span className={styles.avatar}>
        <UserPlus size={18} aria-hidden="true" />
      </span>
      <span className={styles.name}>Add member</span>
      <span className={styles.id}>{position === 'left' ? 'Left' : 'Right'} slot</span>
    </Link>
  );
}

function Node({ node, onSelect, isRoot }) {
  const rank = rankByLevel(node.rankLevel);
  return (
    <button
      type="button"
      className={cx(styles.node, styles[node.status], isRoot && styles.root)}
      onClick={() => onSelect(node.id)}
      aria-label={`${node.name}, ${node.id}, ${node.status}. View this member's tree`}
    >
      <span className={styles.avatar}>
        <UserRound size={20} aria-hidden="true" />
      </span>
      <span className={styles.name}>{node.name}</span>
      <span className={styles.id}>{node.id}</span>
      {rank && <span className={styles.rank}>{rank.name}</span>}

      <span className={styles.tip} role="tooltip">
        <strong>{node.name}</strong>
        <span>Joined {formatDate(node.joinedAt)}</span>
        <span>Sponsor: {node.sponsorId}</span>
        <span className={styles.tipGrid}>
          <span>Left</span>
          <span>Right</span>
          <b>{node.leftCount} members</b>
          <b>{node.rightCount} members</b>
          <b>{formatNumber(node.leftBv)} BV</b>
          <b>{formatNumber(node.rightBv)} BV</b>
        </span>
      </span>
    </button>
  );
}

function Branch({ node, parentId, position, levelsBelow, onSelect, addRoute, isRoot = false }) {
  if (!node) {
    return (
      <li>
        <EmptySlot parentId={parentId} position={position} addRoute={addRoute} />
      </li>
    );
  }

  const hasMore = node.hasMoreLeft || node.hasMoreRight;

  return (
    <li>
      <Node node={node} onSelect={onSelect} isRoot={isRoot} />
      {levelsBelow > 0 ? (
        <ul>
          {['left', 'right'].map((side) => (
            <Branch
              key={side}
              node={node[side]}
              parentId={node.id}
              position={side}
              levelsBelow={levelsBelow - 1}
              onSelect={onSelect}
              addRoute={addRoute}
            />
          ))}
        </ul>
      ) : (
        hasMore && (
          <button type="button" className={styles.more} onClick={() => onSelect(node.id)}>
            View more ↓
          </button>
        )
      )}
    </li>
  );
}

// The tree is wider than small screens: start centred on the root member instead of the far left
const centreScroll = (el) => {
  if (el) el.scrollLeft = (el.scrollWidth - el.clientWidth) / 2;
};

// Renders a tree from teamService.getTree(rootId, depth). Clicking a member re-roots the tree on them.
// Empty slots link to `addRoute` (the public join form by default, Add Member in the admin panel).
export default function BinaryTree({ tree, depth, onSelect, addRoute = ROUTES.REGISTER }) {
  return (
    <div key={tree.id} className={styles.scroller} ref={centreScroll}>
      <ul className={styles.tree}>
        <Branch node={tree} levelsBelow={depth} onSelect={onSelect} addRoute={addRoute} isRoot />
      </ul>
    </div>
  );
}
