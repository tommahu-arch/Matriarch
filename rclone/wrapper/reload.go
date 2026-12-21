// Copyright (c) 2026 tommahu and Claude

package main

import (
	"context"

	"github.com/rclone/rclone/fs/config/configfile"
	"github.com/rclone/rclone/fs/rc"
)

// matriarch/reloadconfig makes rclone read the config file again, after the app has changed it.
func init() {
	rc.Add(rc.Call{
		Path: "matriarch/reloadconfig",
		Fn: func(ctx context.Context, in rc.Params) (rc.Params, error) {
			configfile.Install()
			return nil, nil
		},
		Title: "Read the config file again",
	})
}
