# Host build of pc-sharesd (a compile check and host trials without mounts). The device build uses Android.bp.
#   make          build the host binary: build/pc-sharesd --socket PATH --media DIR --trust-self
CC ?= cc
CFLAGS ?= -O1 -g -Wall -Wextra -Werror -std=gnu11
BUILD := build

all: $(BUILD)/pc-sharesd

$(BUILD):
	mkdir -p $@

$(BUILD)/pc-sharesd: src/main.c | $(BUILD)
	$(CC) $(CFLAGS) -o $@ $<

clean:
	rm -rf $(BUILD)

.PHONY: all clean
