package contract_test

import (
	"context"
	"database/sql"
	"fmt"
	"testing"
	"time"

	queuebox "github.com/alternayte/queuebox/clients/go"
)

// TestSQLServerShutdownDuringClaimLeavesNoTransaction pins the cause of the contract suite hang.
// A shutdown cancels the caller's context. When the claim's transaction takes that context and
// the cancellation lands after the server ran the claim batch but before the commit, database/sql
// rolls the transaction back with the cancelled context. go-mssqldb then returns without rolling
// back on the server, and database/sql keeps the connection, because the driver can reset a
// session. The pool holds a session with the transaction open, and its row locks block every
// later statement on those rows.
//
// The window is a few milliseconds wide, so the test stops a busy worker at many points in its
// claim cycle and checks after each stop that no session keeps a transaction open.
func TestSQLServerShutdownDuringClaimLeavesNoTransaction(t *testing.T) {
	h := &sqlServerHarness{}
	h.start(t)

	observerPool, err := sql.Open("sqlserver", h.dsn())
	if err != nil {
		t.Fatalf("the observer connection did not open: %v", err)
	}
	t.Cleanup(func() { _ = observerPool.Close() })

	observer, err := observerPool.Conn(context.Background())
	if err != nil {
		t.Fatalf("the observer connection did not check out: %v", err)
	}
	t.Cleanup(func() { _ = observer.Close() })

	const cycles = 100

	for cycle := range cycles {
		h.reset(t)

		for i := range 30 {
			h.insertPending(t, pendingRow{source: source, idempotencyKey: fmt.Sprintf("key-%d-%d", cycle, i), payload: "{}"})
		}

		worker, err := queuebox.NewInboxWorker(h.db(), queuebox.Options{
			Source:       source,
			Dialect:      queuebox.DialectSQLServer,
			BatchSize:    3,
			PollInterval: 10 * time.Millisecond,
		})
		if err != nil {
			t.Fatalf("the worker did not build: %v", err)
		}

		ctx, cancel := context.WithCancel(context.Background())
		done := make(chan error, 1)

		go func() {
			done <- worker.Run(ctx, func(context.Context, queuebox.Message, *sql.Tx) error { return nil })
		}()

		// Spread the stops across the claim cycle.
		time.Sleep(time.Duration(5+cycle%40*3) * time.Millisecond)
		cancel()

		select {
		case err := <-done:
			if err != nil {
				t.Fatalf("cycle %d: the worker stopped with an error: %v", cycle, err)
			}
		case <-time.After(30 * time.Second):
			t.Fatalf("cycle %d: the worker did not stop", cycle)
		}

		// database/sql rolls a cancelled transaction back on a goroutine of its own, so a rollback
		// may still be in flight. Only a transaction that stays open is a leak.
		settled := time.Now().Add(2 * time.Second)

		for {
			holders := sqlServerOpenTransactions(t, observer)
			if holders == "" {
				break
			}

			if time.Now().After(settled) {
				t.Fatalf("cycle %d: the shutdown left a transaction open:\n%s", cycle, holders)
			}

			time.Sleep(50 * time.Millisecond)
		}
	}
}

// sqlServerOpenTransactions describes every other user session that keeps a transaction open.
func sqlServerOpenTransactions(t *testing.T, conn *sql.Conn) string {
	t.Helper()

	var count int
	if err := conn.QueryRowContext(context.Background(), `
		SELECT COUNT(*) FROM sys.dm_exec_sessions
		WHERE is_user_process = 1 AND session_id <> @@SPID AND open_transaction_count > 0`,
	).Scan(&count); err != nil {
		t.Fatalf("the open transactions could not be read: %v", err)
	}

	if count == 0 {
		return ""
	}

	return sqlServerLockHolders(context.Background(), conn)
}
