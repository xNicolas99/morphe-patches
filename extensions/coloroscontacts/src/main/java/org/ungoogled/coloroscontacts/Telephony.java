package org.ungoogled.coloroscontacts;

import android.util.Log;

/**
 * OnePlus Contacts' TelephonyManager, SubscriptionManager and SmsManager calls. On ColorOS it is a system app with
 * privileged phone permissions; elsewhere the user grants the phone permission later (or never), and device identifiers
 * (IMSI, SIM serial, ...) stay out of reach of every ordinary app: a refused call threw SecurityException, which crashed
 * the app. On a device without mobile network Android 15 throws UnsupportedOperationException. Such a call answers
 * "nothing" (null, false, 0, an empty list, an invalid subscription) instead.
 */
public final class Telephony {
    private static final String TAG = "UA";

    private Telephony() {
    }

    private static void refused(String call, RuntimeException e) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "telephony: " + call + " refused: " + e.getMessage());
    }

    public static android.telephony.SubscriptionInfo getActiveSubscriptionInfoForSimSlotIndex(android.telephony.SubscriptionManager o, int p0) {
        try {
            return o.getActiveSubscriptionInfoForSimSlotIndex(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getActiveSubscriptionInfoForSimSlotIndex", e);
            return null;
        }
    }

    public static android.telephony.SubscriptionInfo getActiveSubscriptionInfo(android.telephony.SubscriptionManager o, int p0) {
        try {
            return o.getActiveSubscriptionInfo(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getActiveSubscriptionInfo", e);
            return null;
        }
    }

    public static java.util.List getActiveSubscriptionInfoList(android.telephony.SubscriptionManager o) {
        try {
            return o.getActiveSubscriptionInfoList();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getActiveSubscriptionInfoList", e);
            return java.util.Collections.emptyList();
        }
    }

    public static java.util.List getCompleteActiveSubscriptionInfoList(android.telephony.SubscriptionManager o) {
        try {
            return o.getCompleteActiveSubscriptionInfoList();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getCompleteActiveSubscriptionInfoList", e);
            return java.util.Collections.emptyList();
        }
    }

    public static java.lang.String getPhoneNumber(android.telephony.SubscriptionManager o, int p0) {
        try {
            return o.getPhoneNumber(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getPhoneNumber", e);
            return null;
        }
    }

    public static android.telephony.TelephonyManager createForSubscriptionId(android.telephony.TelephonyManager o, int p0) {
        try {
            return o.createForSubscriptionId(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("createForSubscriptionId", e);
            return null;
        }
    }

    public static java.lang.String getNetworkCountryIso(android.telephony.TelephonyManager o) {
        try {
            return o.getNetworkCountryIso();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getNetworkCountryIso", e);
            return null;
        }
    }

    public static java.lang.String getNetworkOperator(android.telephony.TelephonyManager o) {
        try {
            return o.getNetworkOperator();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getNetworkOperator", e);
            return null;
        }
    }

    public static java.lang.String getNetworkOperatorName(android.telephony.TelephonyManager o) {
        try {
            return o.getNetworkOperatorName();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getNetworkOperatorName", e);
            return null;
        }
    }

    public static int getNetworkType(android.telephony.TelephonyManager o) {
        try {
            return o.getNetworkType();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getNetworkType", e);
            return 0;
        }
    }

    public static android.telephony.ServiceState getServiceState(android.telephony.TelephonyManager o) {
        try {
            return o.getServiceState();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getServiceState", e);
            return null;
        }
    }

    public static java.lang.String getSimCountryIso(android.telephony.TelephonyManager o) {
        try {
            return o.getSimCountryIso();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSimCountryIso", e);
            return null;
        }
    }

    public static java.lang.String getSimOperator(android.telephony.TelephonyManager o) {
        try {
            return o.getSimOperator();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSimOperator", e);
            return null;
        }
    }

    public static java.lang.String getSimOperatorName(android.telephony.TelephonyManager o) {
        try {
            return o.getSimOperatorName();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSimOperatorName", e);
            return null;
        }
    }

    public static int getSimState(android.telephony.TelephonyManager o) {
        try {
            return o.getSimState();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSimState", e);
            return 0;
        }
    }

    public static int getSimState(android.telephony.TelephonyManager o, int p0) {
        try {
            return o.getSimState(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSimState", e);
            return 0;
        }
    }

    public static int getSubscriptionId(android.telephony.TelephonyManager o) {
        try {
            return o.getSubscriptionId();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSubscriptionId", e);
            return -1;
        }
    }

    public static int getSubscriptionId(android.telephony.TelephonyManager o, android.telecom.PhoneAccountHandle p0) {
        try {
            return o.getSubscriptionId(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSubscriptionId", e);
            return -1;
        }
    }

    public static int getVoiceNetworkType(android.telephony.TelephonyManager o) {
        try {
            return o.getVoiceNetworkType();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getVoiceNetworkType", e);
            return 0;
        }
    }

    public static boolean hasIccCard(android.telephony.TelephonyManager o) {
        try {
            return o.hasIccCard();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("hasIccCard", e);
            return false;
        }
    }

    public static boolean isDataEnabledForReason(android.telephony.TelephonyManager o, int p0) {
        try {
            return o.isDataEnabledForReason(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isDataEnabledForReason", e);
            return false;
        }
    }

    public static boolean isDataEnabled(android.telephony.TelephonyManager o) {
        try {
            return o.isDataEnabled();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isDataEnabled", e);
            return false;
        }
    }

    public static boolean isDataRoamingEnabled(android.telephony.TelephonyManager o) {
        try {
            return o.isDataRoamingEnabled();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isDataRoamingEnabled", e);
            return false;
        }
    }

    public static boolean isDeviceVoiceCapable(android.telephony.TelephonyManager o) {
        try {
            return o.isDeviceVoiceCapable();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isDeviceVoiceCapable", e);
            return false;
        }
    }

    public static boolean isEmergencyNumber(android.telephony.TelephonyManager o, java.lang.String p0) {
        try {
            return o.isEmergencyNumber(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isEmergencyNumber", e);
            return false;
        }
    }

    public static boolean isNetworkRoaming(android.telephony.TelephonyManager o) {
        try {
            return o.isNetworkRoaming();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isNetworkRoaming", e);
            return false;
        }
    }

    public static boolean isSmsCapable(android.telephony.TelephonyManager o) {
        try {
            return o.isSmsCapable();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isSmsCapable", e);
            return false;
        }
    }

    public static boolean isVoiceCapable(android.telephony.TelephonyManager o) {
        try {
            return o.isVoiceCapable();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isVoiceCapable", e);
            return false;
        }
    }

    public static void registerTelephonyCallback(android.telephony.TelephonyManager o, java.util.concurrent.Executor p0, android.telephony.TelephonyCallback p1) {
        try {
            o.registerTelephonyCallback(p0, p1);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("registerTelephonyCallback", e);
            // Skipped.
        }
    }

    public static void setDataEnabled(android.telephony.TelephonyManager o, boolean p0) {
        try {
            o.setDataEnabled(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("setDataEnabled", e);
            // Skipped.
        }
    }

    public static void unregisterTelephonyCallback(android.telephony.TelephonyManager o, android.telephony.TelephonyCallback p0) {
        try {
            o.unregisterTelephonyCallback(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("unregisterTelephonyCallback", e);
            // Skipped.
        }
    }

    public static void addOnSubscriptionsChangedListener(android.telephony.SubscriptionManager o, java.util.concurrent.Executor p0, android.telephony.SubscriptionManager.OnSubscriptionsChangedListener p1) {
        try {
            o.addOnSubscriptionsChangedListener(p0, p1);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("addOnSubscriptionsChangedListener", e);
        }
    }

    public static int getActiveModemCount(android.telephony.TelephonyManager o) {
        try {
            return o.getActiveModemCount();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getActiveModemCount", e);
            return 1;
        }
    }

    /** A system API (hidden from ordinary apps, NoSuchMethodError): the active subscriptions stand in. */
    public static java.util.List getAvailableSubscriptionInfoList(android.telephony.SubscriptionManager o) {
        try {
            return o.getActiveSubscriptionInfoList();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getAvailableSubscriptionInfoList", e);
            return java.util.Collections.emptyList();
        }
    }

    public static int getPhoneType(android.telephony.TelephonyManager o) {
        try {
            return o.getPhoneType();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getPhoneType", e);
            return android.telephony.TelephonyManager.PHONE_TYPE_GSM;
        }
    }

    public static java.lang.String getPrimaryImei(android.telephony.TelephonyManager o) {
        try {
            return o.getPrimaryImei();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getPrimaryImei", e);
            return null;
        }
    }

    public static java.lang.String getVoiceMailAlphaTag(android.telephony.TelephonyManager o) {
        try {
            return o.getVoiceMailAlphaTag();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getVoiceMailAlphaTag", e);
            return null;
        }
    }

    public static java.lang.String getVoiceMailNumber(android.telephony.TelephonyManager o) {
        try {
            return o.getVoiceMailNumber();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getVoiceMailNumber", e);
            return null;
        }
    }

    public static android.net.Uri getVoicemailRingtoneUri(android.telephony.TelephonyManager o, android.telecom.PhoneAccountHandle p0) {
        try {
            return o.getVoicemailRingtoneUri(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getVoicemailRingtoneUri", e);
            return null;
        }
    }

    public static boolean isVoicemailVibrationEnabled(android.telephony.TelephonyManager o, android.telecom.PhoneAccountHandle p0) {
        try {
            return o.isVoicemailVibrationEnabled(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("isVoicemailVibrationEnabled", e);
            return false;
        }
    }

    public static void sendDialerSpecialCode(android.telephony.TelephonyManager o, java.lang.String p0) {
        try {
            o.sendDialerSpecialCode(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("sendDialerSpecialCode", e);
        }
    }

    public static java.lang.String getImei(android.telephony.TelephonyManager o) {
        try {
            return o.getImei();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getImei", e);
            return null;
        }
    }

    public static java.lang.String getImei(android.telephony.TelephonyManager o, int p0) {
        try {
            return o.getImei(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getImei", e);
            return null;
        }
    }

    public static java.lang.String getMeid(android.telephony.TelephonyManager o) {
        try {
            return o.getMeid();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getMeid", e);
            return null;
        }
    }

    public static java.lang.String getMeid(android.telephony.TelephonyManager o, int p0) {
        try {
            return o.getMeid(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getMeid", e);
            return null;
        }
    }

    public static java.lang.String getDeviceId(android.telephony.TelephonyManager o) {
        try {
            return o.getDeviceId();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getDeviceId", e);
            return null;
        }
    }

    public static java.lang.String getDeviceId(android.telephony.TelephonyManager o, int p0) {
        try {
            return o.getDeviceId(p0);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getDeviceId", e);
            return null;
        }
    }

    public static java.lang.String getLine1Number(android.telephony.TelephonyManager o) {
        try {
            return o.getLine1Number();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getLine1Number", e);
            return null;
        }
    }

    public static java.lang.String getSubscriberId(android.telephony.TelephonyManager o) {
        try {
            return o.getSubscriberId();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSubscriberId", e);
            return null;
        }
    }

    public static java.lang.String getSimSerialNumber(android.telephony.TelephonyManager o) {
        try {
            return o.getSimSerialNumber();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getSimSerialNumber", e);
            return null;
        }
    }

    public static android.os.PersistableBundle getCarrierConfig(android.telephony.TelephonyManager o) {
        try {
            return o.getCarrierConfig();
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("getCarrierConfig", e);
            return null;
        }
    }

    public static void listen(android.telephony.TelephonyManager o, android.telephony.PhoneStateListener p0, int p1) {
        try {
            o.listen(p0, p1);
        } catch (SecurityException | UnsupportedOperationException e) {
            refused("listen", e);
        }
    }
}
