package com.studytime.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Looper;
import android.widget.EditText;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AccountFlowTest {
    private Context context;

    @Before public void setup() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase("studytime.db");
        AccountSession.save(context, AccountSession.SIGNED_OUT);
    }

    @Test public void registrationAndLoginUseTheStoredPasswordAndRememberSession() throws Exception {
        try (ActivityController<AuthActivity> flow = Robolectric.buildActivity(AuthActivity.class).setup().visible()) {
            AuthActivity auth = flow.get();
            auth.findViewById(R.id.authOtherMode).performClick();
            input(auth, R.id.authName, "Nguyễn Minh Anh");
            input(auth, R.id.authEmail, "MinhAnh@EXAMPLE.COM ");
            input(auth, R.id.authPassword, "VnPassword#2026");
            input(auth, R.id.authConfirm, "different");
            auth.findViewById(R.id.authSubmit).performClick();
            assertEquals(auth.getString(R.string.password_mismatch),
                    ((TextView) auth.findViewById(R.id.authError)).getText().toString());

            input(auth, R.id.authConfirm, "VnPassword#2026");
            auth.findViewById(R.id.authSubmit).performClick();
            waitFor(() -> AccountSession.activeId(context) > 0);
            assertEquals(MainActivity.class.getName(), shadowOf(auth).getNextStartedActivity().getComponent().getClassName());
        }

        long account = AccountSession.activeId(context);
        try (ActivityController<AuthActivity> reopened = Robolectric.buildActivity(AuthActivity.class).setup()) {
            Intent route = shadowOf(reopened.get()).getNextStartedActivity();
            assertEquals(MainActivity.class.getName(), route.getComponent().getClassName());
        }
        ReminderScheduler.endSession(context, account);
        assertEquals(AccountSession.SIGNED_OUT, AccountSession.activeId(context));

        try (ActivityController<AuthActivity> flow = Robolectric.buildActivity(AuthActivity.class).setup().visible()) {
            AuthActivity auth = flow.get();
            input(auth, R.id.authEmail, "minhanh@example.com");
            input(auth, R.id.authPassword, "incorrect");
            auth.findViewById(R.id.authSubmit).performClick();
            waitFor(() -> auth.getString(R.string.auth_invalid).contentEquals(
                    ((TextView) auth.findViewById(R.id.authError)).getText()));
            assertEquals(AccountSession.SIGNED_OUT, AccountSession.activeId(context));

            input(auth, R.id.authPassword, "VnPassword#2026");
            auth.findViewById(R.id.authSubmit).performClick();
            waitFor(() -> AccountSession.activeId(context) == account);
        }
    }

    @Test public void firstAccountClaimsOldCoursesAndASecondAccountCannotReadOrChangeThem() throws Exception {
        Course original = new Course();
        original.title = "Lịch từ bản 2.1";
        try (DatabaseHelper previous = new DatabaseHelper(context, AccountSession.LEGACY)) {
            original.id = previous.saveCourse(original);
        }
        Account first;
        Account second;
        try (AccountStore accounts = new AccountStore(context)) {
            first = register(accounts, "Minh Anh", "anh@example.com");
            second = register(accounts, "Bình", "binh@example.com");
            assertThrows(IllegalArgumentException.class,
                    () -> register(accounts, "Tên khác", " ANH@example.com "));
        }
        try (DatabaseHelper a = new DatabaseHelper(context, first.id);
             DatabaseHelper b = new DatabaseHelper(context, second.id)) {
            assertEquals(original.title, a.getCourse(original.id).title);
            assertNull(b.getCourse(original.id));
            assertThrows(IllegalStateException.class, () -> b.saveCourse(original));
            b.deleteCourse(original.id);
            assertNotNull(a.getCourse(original.id));

            CustomReminder reminder = new CustomReminder();
            reminder.title = "Lời nhắc của Bình";
            reminder.atMillis = System.currentTimeMillis() + 3600_000L;
            reminder.id = b.saveReminder(reminder);
            assertNull(a.getReminder(reminder.id));
            long message = b.recordNotification("test", 0, 42, 42, "Tin riêng", "Nội dung");
            assertEquals(1, b.unreadCount());
            assertEquals(0, a.unreadCount());
            a.deleteInboxItem(message);
            assertEquals(1, b.getInbox().size());

            BackupManager.replace(context, a, BackupManager.parse("{\"app\":\"StudyTime\",\"version\":1,\"courses\":[],\"exams\":[]}"));
            assertTrue(a.getCourses().isEmpty());
            assertEquals(1, b.getReminders().size());
            assertEquals(1, b.getInbox().size());
            assertEquals("Lời nhắc của Bình", BackupManager.parse(BackupManager.exportJson(b)).reminders.get(0).title);
        }
    }

    @Test public void profileAvatarAndNewPasswordPersistAndNameAppearsOnHome() {
        byte[] picture;
        Bitmap bitmap = Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF797AFE);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, bytes);
        picture = bytes.toByteArray();
        bitmap.recycle();
        long accountId;
        try (AccountStore accounts = new AccountStore(context)) {
            Account owner = register(accounts, "Tên ban đầu", "avatar@example.com");
            accountId = owner.id;
            accounts.updateProfile(accountId, "Nam Lê", picture);
            assertThrows(IllegalArgumentException.class,
                    () -> accounts.changePassword(accountId, "wrong".toCharArray(), "NewPassword#20".toCharArray()));
            accounts.changePassword(accountId, "StudyTimeTest#1".toCharArray(), "NewPassword#20".toCharArray());
        }
        try (AccountStore accounts = new AccountStore(context)) {
            assertArrayEquals(picture, accounts.find(accountId).avatar);
            assertNull(accounts.authenticate("avatar@example.com", "StudyTimeTest#1".toCharArray()));
            assertEquals(accountId, accounts.authenticate("avatar@example.com", "NewPassword#20".toCharArray()).id);
        }
        AccountSession.save(context, accountId);
        try (ActivityController<MainActivity> flow = Robolectric.buildActivity(MainActivity.class).setup().visible()) {
            MainActivity main = flow.get();
            assertEquals("Chào, Nam Lê", ((TextView) main.findViewById(R.id.homeName)).getText().toString());
            assertEquals(android.view.View.VISIBLE, main.findViewById(R.id.homeAvatarImage).getVisibility());
            main.findViewById(R.id.homeProfile).performClick();
            assertEquals(ProfileActivity.class.getName(), shadowOf(main).getNextStartedActivity().getComponent().getClassName());
        }
    }

    @Test public void signedOutUserIsDirectedToLoginFromAnOldNotification() {
        Intent oldNotification = new Intent(context, InboxActivity.class)
                .putExtra(AccountSession.EXTRA_ACCOUNT, 99L).putExtra(ReminderReceiver.EXTRA_INBOX, 5L);
        try (ActivityController<InboxActivity> activity = Robolectric.buildActivity(InboxActivity.class, oldNotification).setup()) {
            assertEquals(AuthActivity.class.getName(),
                    shadowOf(activity.get()).getNextStartedActivity().getComponent().getClassName());
        }
    }

    private static Account register(AccountStore accounts, String name, String email) {
        return accounts.register(name, email, "StudyTimeTest#1".toCharArray());
    }

    private static void input(android.app.Activity activity, int id, String value) {
        EditText field = activity.findViewById(id);
        field.setText(value);
    }

    private static void waitFor(java.util.function.BooleanSupplier condition) throws Exception {
        long until = System.nanoTime() + Duration.ofSeconds(12).toNanos();
        while (System.nanoTime() < until) {
            shadowOf(Looper.getMainLooper()).idle();
            if (condition.getAsBoolean()) return;
            Thread.sleep(35);
        }
        fail("The account operation did not finish.");
    }
}
