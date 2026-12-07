package nl.enadeag.carchargeplanner.platform.linux;

import nl.enadeag.carchargeplanner.engine.secrets.Keychain;
import nl.enadeag.carchargeplanner.engine.secrets.KeychainException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import org.freedesktop.dbus.DBusPath;
import org.freedesktop.dbus.connections.impl.DBusConnection;
import org.freedesktop.dbus.errors.NoReply;
import org.freedesktop.dbus.errors.ServiceUnknown;
import org.freedesktop.dbus.errors.Timeout;
import org.freedesktop.dbus.exceptions.DBusException;
import org.freedesktop.dbus.exceptions.DBusExecutionException;
import org.freedesktop.dbus.interfaces.DBus;
import org.freedesktop.dbus.interfaces.Properties;
import org.freedesktop.dbus.types.Variant;

/**
 * The keychain on Linux: our own small client of the Secret Service (GNOME Keyring, KWallet) over D-Bus. Libraries
 * such as java-keyring are built for an older dbus-java and cannot sit next to the one the tray uses.
 *
 * <p>Items are found by two attributes, the application and the entry's name, in the default collection (the login
 * keyring). A locked collection is reported as {@link KeychainException.Kind#LOCKED} by reads, writes and deletes,
 * which never prompt: the owner unlocks the keyring outside the app.
 *
 * <p>The session uses the "plain" algorithm: the value crosses the owner's own session bus unencrypted, as with any
 * other message on it; the bus is not reachable by other users.
 *
 * <p>One connection of its own is kept open from the first call until {@link #close()}, and made again after a call
 * failed. A new connection first asks the bus whether a Secret Service is there or can be started, so a desktop
 * without one costs no wait. Each call gets {@link #REPLY_TIMEOUT} to answer: dbus-java's own wait is 20 seconds per
 * message, for the whole process, and a call here sends several. Calls take turns. A call that gives up, by its
 * timeout or an interrupt, stops its step: one that has not started never runs, one waiting to connect leaves, and a
 * connection it makes after all is closed instead of kept, so a step given up on before it sent anything never sends
 * it. A message already sent may
 * still be carried out by the service, so a write reported as failed may have landed. {@link #close()} stops a step
 * the same way.
 */
public final class SecretServiceKeychain implements Keychain {

    /** How long one call (a read, a write or a delete, of several messages) may take before it counts as failed. */
    public static final Duration REPLY_TIMEOUT = Duration.ofSeconds(5);

    private static final String LABEL_PROPERTY = "org.freedesktop.Secret.Item.Label";
    private static final String ATTRIBUTES_PROPERTY = "org.freedesktop.Secret.Item.Attributes";

    private interface Step<T> {
        T run(DBusConnection bus) throws DBusException, KeychainException;
    }

    private final BusConnector connector;
    private final String application;
    private final Duration replyTimeout;
    private final Object turn = new Object();
    /**
     * Held while a connection is made: a step its caller gave up on may still be making one, and two steps that each
     * made one would close the other's while it is in use. Taken interruptibly, so a step given up on stops waiting.
     * dbus-java bounds neither the socket's connect nor its authentication, so that interrupt is what ends a connect
     * that hangs, after the reply timeout.
     */
    private final ReentrantLock connecting = new ReentrantLock();
    /**
     * Counts the calls given up on and the closings; a step whose count changed while it connected closes what it
     * made instead of keeping it, as nothing waits for it any more.
     */
    private final AtomicLong givenUp = new AtomicLong();
    /** The connection, once made; set by the step that made it, and kept only while its call was not given up on. */
    private final AtomicReference<DBusConnection> connection = new AtomicReference<>();

    /**
     * Makes the keychain with the usual reply timeout; nothing is connected yet.
     *
     * @param connector opens the keychain's own connection, at the first call and again after one failed
     * @param application the attribute that tells this app's items from others', such as "car-charge-planner"
     */
    public SecretServiceKeychain(BusConnector connector, String application) {
        this(connector, application, REPLY_TIMEOUT);
    }

    /**
     * Makes the keychain; nothing is connected yet.
     *
     * @param connector opens the keychain's own connection, at the first call and again after one failed
     * @param application the attribute that tells this app's items from others', such as "car-charge-planner"
     * @param replyTimeout how long one call may take, more than zero
     * @throws IllegalArgumentException when the timeout is null, zero or negative
     */
    public SecretServiceKeychain(BusConnector connector, String application, Duration replyTimeout) {
        if (replyTimeout == null || replyTimeout.isNegative() || replyTimeout.isZero()) {
            throw new IllegalArgumentException("the reply timeout must be more than zero, not " + replyTimeout);
        }
        this.connector = connector;
        this.application = application;
        this.replyTimeout = replyTimeout;
    }

    @Override
    public Optional<String> read(String name) throws KeychainException {
        return callTimed(bus -> {
            var found = service(bus).SearchItems(attributes(name));
            if (found.first.isEmpty()) {
                if (!found.second.isEmpty()) {
                    throw locked();
                }
                return Optional.<String>empty();
            }
            var session = openSession(bus);
            var secret = service(bus).GetSecrets(List.of(found.first.getFirst()), session).values().iterator().next();
            return Optional.of(new String(secret.value, StandardCharsets.UTF_8));
        });
    }

    @Override
    public void write(String name, String value) throws KeychainException {
        callTimed(bus -> {
            requireUnlocked(bus);
            var collection = bus.getRemoteObject(SecretService.BUS_NAME, SecretService.DEFAULT_COLLECTION,
                    SecretService.Collection.class);
            var secret = new SecretService.Secret(openSession(bus), new byte[0], value.getBytes(StandardCharsets.UTF_8),
                    "text/plain; charset=utf8");
            var created = collection.CreateItem(Map.of(
                    LABEL_PROPERTY, new Variant<>("Car charge planner: " + name),
                    ATTRIBUTES_PROPERTY, new Variant<>(attributes(name), "a{ss}")), secret, true);
            if (!SecretService.NO_OBJECT.equals(created.second.getPath())) {
                throw locked(); // it would need the owner's password
            }
            return null;
        });
    }

    @Override
    public void delete(String name) throws KeychainException {
        callTimed(bus -> {
            var found = service(bus).SearchItems(attributes(name));
            if (!found.second.isEmpty()) {
                throw locked(); // a locked item cannot be removed without the owner's password
            }
            for (var item : found.first) {
                var prompt = bus.getRemoteObject(SecretService.BUS_NAME, item.getPath(), SecretService.Item.class)
                        .Delete();
                if (!SecretService.NO_OBJECT.equals(prompt.getPath())) {
                    throw locked(); // it would need the owner's password
                }
            }
            return null;
        });
    }

    /**
     * Stops a call's step that is still connecting, and closes the connection, when there is one; a later call makes a
     * new one.
     */
    @Override
    public void close() {
        givenUp.incrementAndGet();
        disconnect();
    }

    private Map<String, String> attributes(String name) {
        return Map.of("application", application, "name", name);
    }

    private static SecretService.Service service(DBusConnection bus) throws DBusException {
        return bus.getRemoteObject(SecretService.BUS_NAME, SecretService.SERVICE_PATH, SecretService.Service.class);
    }

    private static DBusPath openSession(DBusConnection bus) throws DBusException {
        return service(bus).OpenSession("plain", new Variant<>("")).second;
    }

    private static void requireUnlocked(DBusConnection bus) throws DBusException, KeychainException {
        var properties =
                bus.getRemoteObject(SecretService.BUS_NAME, SecretService.DEFAULT_COLLECTION, Properties.class);
        Boolean locked = properties.Get(SecretService.COLLECTION_INTERFACE, "Locked");
        if (locked) {
            throw locked();
        }
    }

    private static KeychainException locked() {
        return new KeychainException(KeychainException.Kind.LOCKED, "the keyring is locked");
    }

    /**
     * Runs a step over the connection, in time. The step runs on a thread of its own, as dbus-java's calls block:
     * when it takes too long, the step is given up on and the connection is closed, which ends its wait for an answer.
     */
    private <T> T callTimed(Step<T> step) throws KeychainException {
        synchronized (turn) {
            var asked = givenUp.get();
            var call = new FutureTask<T>(() -> lockedOrAsIs(step, ensureConnection(asked)));
            Thread.ofVirtual().name("keychain").start(call);
            try {
                return call.get(replyTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException _) {
                giveUp(call);
                throw new KeychainException(KeychainException.Kind.NO_ANSWER,
                        "the Secret Service did not answer within " + replyTimeout.toMillis() + " ms");
            } catch (InterruptedException e) {
                giveUp(call);
                Thread.currentThread().interrupt();
                throw new KeychainException(KeychainException.Kind.NO_ANSWER,
                        "interrupted while waiting for the Secret Service", e);
            } catch (ExecutionException e) {
                if (e.getCause() instanceof KeychainException refused) {
                    throw refused; // the Secret Service answered: the connection is fine
                }
                // no session bus, no Secret Service, or it refused; dbus-java reports a refusal as a RuntimeException
                disconnect();
                throw new KeychainException(kind(e.getCause()), "the Secret Service could not be used ("
                        + (e.getCause() == null ? "unknown" : e.getCause().getClass().getSimpleName()) + ")",
                        e.getCause());
            }
        }
    }

    /**
     * Stops a step nothing waits for any more: one not started never runs, one waiting to connect leaves, and a
     * connection it is making is closed once made; the open connection is closed, ending a message's wait. What the
     * step had not sent yet is never sent; a message already sent may still be carried out by the service.
     */
    private void giveUp(FutureTask<?> call) {
        givenUp.incrementAndGet();
        disconnect();
        call.cancel(true);
    }

    /**
     * No bus or no service is unavailable, no reply is no answer, and another error the service answered with is a
     * refusal. dbus-java gives the bus's own errors as classes of their own, and the service's as a plain
     * DBusExecutionException.
     */
    private static KeychainException.Kind kind(Throwable failure) {
        if (failure instanceof NoReply || failure instanceof Timeout) {
            return KeychainException.Kind.NO_ANSWER;
        }
        if (failure instanceof ServiceUnknown) {
            return KeychainException.Kind.UNAVAILABLE;
        }
        return failure instanceof DBusExecutionException ? KeychainException.Kind.REFUSED
                : KeychainException.Kind.UNAVAILABLE;
    }

    /**
     * Runs the step; an error the service answers with while the keyring is locked, such as its {@code IsLocked}
     * error, counts as locked. dbus-java does not keep the error's name, so the keyring is asked instead.
     */
    private static <T> T lockedOrAsIs(Step<T> step, DBusConnection bus) throws DBusException, KeychainException {
        try {
            return step.run(bus);
        } catch (DBusExecutionException e) {
            boolean locked;
            try {
                locked = bus.getRemoteObject(SecretService.BUS_NAME, SecretService.DEFAULT_COLLECTION,
                        Properties.class).<Boolean>Get(SecretService.COLLECTION_INTERFACE, "Locked");
            } catch (DBusException | RuntimeException _) {
                locked = false;
            }
            if (locked) {
                throw locked();
            }
            throw e;
        }
    }

    /**
     * The open connection, or a new one to a bus that has a Secret Service, for a step whose call was asked when
     * {@link #givenUp} stood at {@code asked}.
     *
     * @throws InterruptedException when the step was given up on while it waited for another step's connecting
     */
    private DBusConnection ensureConnection(long asked)
            throws DBusException, KeychainException, InterruptedException {
        connecting.lockInterruptibly();
        try {
            if (givenUp.get() != asked) {
                throw givenUpOn();
            }
            var open = connection.get();
            if (open != null && open.isConnected()) {
                return open;
            }
            var made = connector.connect();
            try {
                requireSecretService(made);
            } catch (DBusException | KeychainException | RuntimeException e) {
                closeQuietly(made);
                throw e;
            }
            var before = connection.getAndSet(made);
            if (before != null) {
                closeQuietly(before);
            }
            // checked after it is set, so a give-up or close() that this check misses finds it and closes it itself
            if (givenUp.get() != asked) {
                if (connection.compareAndSet(made, null)) {
                    closeQuietly(made);
                }
                throw givenUpOn();
            }
            return made;
        } finally {
            connecting.unlock();
        }
    }

    private static KeychainException givenUpOn() {
        return new KeychainException(KeychainException.Kind.NO_ANSWER,
                "the call was given up on, or the keychain closed, while it connected");
    }

    /** Asks the bus itself, which always answers, so a call is never sent to a name nobody owns or can start. */
    private static void requireSecretService(DBusConnection bus) throws DBusException, KeychainException {
        var daemon = bus.getRemoteObject("org.freedesktop.DBus", "/org/freedesktop/DBus", DBus.class);
        if (!Arrays.asList(daemon.ListNames()).contains(SecretService.BUS_NAME)
                && !Arrays.asList(daemon.ListActivatableNames()).contains(SecretService.BUS_NAME)) {
            throw new KeychainException(KeychainException.Kind.UNAVAILABLE,
                    "there is no Secret Service on the session bus");
        }
    }

    private void disconnect() {
        var open = connection.getAndSet(null);
        if (open != null) {
            closeQuietly(open);
        }
    }

    private static void closeQuietly(DBusConnection bus) {
        try {
            bus.close();
        } catch (IOException _) {
            // it is not used again either way
        }
    }
}
