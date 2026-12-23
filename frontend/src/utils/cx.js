// Join truthy class names: cx('a', cond && 'b') => 'a b'
const cx = (...classes) => classes.filter(Boolean).join(' ');

export default cx;
