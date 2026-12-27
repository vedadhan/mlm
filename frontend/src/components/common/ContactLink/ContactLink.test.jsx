import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import ContactLink from './ContactLink';

describe('ContactLink', () => {
  it('shows the address only after a click', async () => {
    const { container } = render(<ContactLink kind="email" />);
    expect(container.innerHTML).not.toContain('@');
    await userEvent.click(screen.getByRole('button', { name: 'Show email' }));
    expect(screen.getByRole('link').getAttribute('href')).toMatch(/^mailto:\S+@\S+$/);
  });
});
