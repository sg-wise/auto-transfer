package com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking;

public enum JpyLadUnusedFundsTrackingState {
    TRACKING_STARTED,
    FIRST_REMINDER_SENT,
    SECOND_REMINDER_SENT,
    TRACKING_STOPPED_MAX_REMINDERS,
    TRACKING_STOPPED_FUNDS_USED,
    TRACKING_STOPPED_NEW_RECEIVE
}
