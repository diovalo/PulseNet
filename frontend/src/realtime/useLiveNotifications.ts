import { Client, ReconnectionTimeMode } from '@stomp/stompjs';
import { useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { accessToken } from '../api/client';
import type { Notification } from '../api/types';
import { describeNotification, notificationHref } from '../features/notifications/describe';
import { showToast } from '../lib/toast';

/**
 * Keeps one WebSocket open while signed in.
 *
 * Reconnects with exponential back-off. After every (re)connect the count and the list are fetched
 * again, because anything that happened in between was only stored, not pushed.
 */
export function useLiveNotifications(userId: number | undefined) {
  const queryClient = useQueryClient();

  useEffect(() => {
    if (!userId) return;
    const scheme = location.protocol === 'https:' ? 'wss' : 'ws';
    const refetch = () => {
      void queryClient.invalidateQueries({ queryKey: ['unread'] });
      void queryClient.invalidateQueries({ queryKey: ['notifications'] });
    };
    const client = new Client({
      brokerURL: `${scheme}://${location.host}/ws`,
      reconnectDelay: 1_000,
      maxReconnectDelay: 30_000,
      reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
      heartbeatIncoming: 20_000,
      heartbeatOutgoing: 20_000,
      beforeConnect: async (self) => {
        const token = await accessToken().catch(() => null);
        self.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
      },
      onConnect: () => {
        client.subscribe('/user/queue/notifications', (message) => {
          const notification = JSON.parse(message.body) as Notification;
          showToast(describeNotification(notification), { href: notificationHref(notification) });
          refetch();
        });
        refetch();
      },
    });
    client.activate();
    return () => void client.deactivate();
  }, [userId, queryClient]);
}
