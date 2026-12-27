import { fireEvent, render, renderHook, screen } from '@testing-library/react';

import BotTrap from '@/components/common/BotTrap/BotTrap';
import useBotTrap from '@/hooks/useBotTrap';

describe('useBotTrap', () => {
  afterEach(() => vi.useRealTimers());

  it('accepts people and stops scripts', () => {
    vi.useFakeTimers();
    const { isBot, trapRef } = renderHook(() => useBotTrap()).result.current;
    render(<BotTrap ref={trapRef} />);
    expect(isBot()).toBe(true); // sent at once
    vi.advanceTimersByTime(3000);
    expect(isBot()).toBe(false);
    fireEvent.change(screen.getByLabelText('Leave this empty'), { target: { value: 'spam' } });
    expect(isBot()).toBe(true);
  });
});
