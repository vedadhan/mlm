export const retailMargin = ({ mrp, dp }) => Math.round(((mrp - dp) / mrp) * 100);
