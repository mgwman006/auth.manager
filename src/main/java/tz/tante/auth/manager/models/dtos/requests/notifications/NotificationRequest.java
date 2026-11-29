package tz.tante.auth.manager.models.dtos.requests.notifications;

import tz.tante.auth.manager.enums.NotificationType;

public record NotificationRequest(
  String title,
  String message,
  NotificationType type,
  String recipientPhoneNumber,
  String recipientEmail,
  String referenceType,
  String referenceId
)
{
}

