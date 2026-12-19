package com.itsthejimjam.realcamera.test.harness.impl;

import java.util.concurrent.Phaser;
import java.util.concurrent.Semaphore;

import org.apache.commons.lang3.function.FailableRunnable;
import org.apache.commons.lang3.mutable.MutableObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.Minecraft;

/**
 * One tick of the client and one tick of the server (when there is one) per tick of the test.
 *
 * <p>The design follows Fabric's client game test API (Apache-2.0; same idea, own code): a Phaser with two phases.
 * <ul>
 *   <li>TICK: the client thread and the server thread each run one tick; the test thread waits.</li>
 *   <li>TEST: the test thread runs; the client and server threads wait on a semaphore each, where the test thread can
 *       hand them a task ({@code runOnClient} / {@code runOnServer}) that they run and report back.</li>
 * </ul>
 * The client waits in the TEST phase right after its task queue ran (so everything that came in over the network and
 * from other threads has been handled); the server right after {@code waitUntilNextTick}. A new tick starts when the
 * test thread asks for one: it frees both semaphores with no task, and all three meet at the phaser again.
 */
public final class Lockstep {
	private Lockstep() {
	}

	private static final Logger LOG = LoggerFactory.getLogger("realcamera-harness");

	public static final int TICK = 0;
	public static final int TEST = 1;

	private static final Phaser PHASER = new Phaser();
	private static volatile boolean phasesOn = true;

	public static volatile boolean clientRunning;
	public static volatile boolean clientCanTakeTasks;
	private static final Semaphore CLIENT_WAIT = new Semaphore(0);

	public static volatile boolean serverRunning;
	public static volatile boolean serverCanTakeTasks;
	private static final Semaphore SERVER_WAIT = new Semaphore(0);

	public static volatile Thread testThread;
	private static final Semaphore TEST_WAIT = new Semaphore(0);
	public static volatile Throwable testFailure;
	/** The task the test thread handed over, while it waits for it. */
	public static volatile Runnable taskToRun;
	private static volatile boolean crashed;

	// ---- the phases ----

	/** Arrives at the barriers until the one that opens {@code phase} has been passed. */
	public static void enter(int phase) {
		while (phasesOn && nextPhase() != phase) {
			PHASER.arriveAndAwaitAdvance();
		}
		if (phasesOn) {
			PHASER.arriveAndAwaitAdvance();
		}
	}

	public static int currentPhase() {
		return (nextPhase() - 1) & 1;
	}

	private static int nextPhase() {
		return PHASER.getPhase() & 1;
	}

	public static void register() {
		PHASER.register();
	}

	public static void deregister() {
		PHASER.arriveAndDeregister();
	}

	public static boolean crashed() {
		return crashed;
	}

	public static void setCrashed() {
		phasesOn = false;
		crashed = true;
	}

	// ---- the client thread's side ----

	/** Called by the client thread when its tick's tasks are done: waits for the test thread's turn, runs its tasks. */
	public static void clientWaitsForTest() {
		clientCanTakeTasks = true;
		enter(TEST);
		serveTasks(CLIENT_WAIT);
		enter(TICK);
	}

	public static void serverWaitsForTest() {
		serverCanTakeTasks = true;
		enter(TEST);
		serveTasks(SERVER_WAIT);
		enter(TICK);
	}

	private static void serveTasks(Semaphore mine) {
		if (testThread == null) {
			return;
		}
		while (true) {
			try {
				mine.acquire();
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}
			Runnable task = taskToRun;
			if (task == null) {
				return;   // no task: the test thread wants the next tick
			}
			task.run();
		}
	}

	public static void clientEnded() {
		if (clientRunning) {
			clientCanTakeTasks = false;
			PHASER.arriveAndDeregister();
			clientRunning = false;
		}
	}

	public static void serverEnded() {
		serverCanTakeTasks = false;
		PHASER.arriveAndDeregister();
		serverRunning = false;
	}

	// ---- the test thread's side ----

	public static void startTestThread(Runnable body) {
		if (testThread != null) {
			throw new IllegalStateException("There is already a test thread running");
		}
		Thread t = new Thread(() -> {
			PHASER.register();
			enter(TEST);
			try {
				body.run();
			} catch (Throwable e) {
				testFailure = e;
			} finally {
				if (clientCanTakeTasks) {
					runOnClient(() -> Minecraft.getInstance().stop());
				}
				if (testFailure != null) {
					LOG.error("Client tests failed with an exception", testFailure);
				}
				testThreadEnded();
			}
		}, "Test thread");
		t.setDaemon(true);
		testThread = t;
		t.start();
	}

	private static void testThreadEnded() {
		testThread = null;
		phasesOn = false;
		PHASER.arriveAndDeregister();
		if (clientCanTakeTasks) {
			CLIENT_WAIT.release();
		}
		if (serverCanTakeTasks) {
			SERVER_WAIT.release();
		}
	}

	public static void checkTestThread(String what) {
		if (Thread.currentThread() != testThread) {
			throw new IllegalStateException(what + " can only be called from the test thread");
		}
	}

	/** One tick: let the client and server run theirs, come back when both are waiting again. */
	public static void nextTick() {
		checkTestThread("nextTick");
		if (clientCanTakeTasks) {
			CLIENT_WAIT.release();
		}
		if (serverCanTakeTasks) {
			SERVER_WAIT.release();
		}
		enter(TEST);
		if (crashed) {
			testThreadEnded();
			try {
				new Semaphore(0).acquire();   // the game is going down: stop here for good
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}
		}
	}

	public static <E extends Throwable> void runOnClient(FailableRunnable<E> action) throws E {
		checkTestThread("runOnClient");
		if (!clientCanTakeTasks) {
			throw new IllegalStateException("runOnClient called when no client is running");
		}
		handOver(action, CLIENT_WAIT);
	}

	public static <E extends Throwable> void runOnServer(FailableRunnable<E> action) throws E {
		checkTestThread("runOnServer");
		if (!serverCanTakeTasks) {
			throw new IllegalStateException("runOnServer called when no server is running");
		}
		handOver(action, SERVER_WAIT);
	}

	private static <E extends Throwable> void handOver(FailableRunnable<E> action, Semaphore target) throws E {
		MutableObject<Throwable> thrown = new MutableObject<>();
		taskToRun = () -> {
			try {
				action.run();
			} catch (Throwable e) {
				thrown.setValue(e);
			} finally {
				taskToRun = null;
				TEST_WAIT.release();
			}
		};
		target.release();
		try {
			TEST_WAIT.acquire();
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
		if (thrown.getValue() != null) {
			@SuppressWarnings("unchecked")
			E e = (E) thrown.getValue();
			throw e;
		}
	}
}
