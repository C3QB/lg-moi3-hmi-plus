/* Keep the real HTTP and handover code. Supply one controlled RTP packet. */
#include <arpa/inet.h>
#include <sys/eventfd.h>
#include <sys/socket.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static const char *packet_mode;

static int rtp_socket(int domain, int type, int protocol)
{
    (void)domain; (void)type; (void)protocol;
    return eventfd(1, EFD_CLOEXEC | EFD_NONBLOCK);
}

static int rtp_bind(int fd, const struct sockaddr *addr, socklen_t len)
{
    (void)fd; (void)addr; (void)len;
    return 0;
}

static int rtp_option(int fd, int level, int name, const void *value, socklen_t len)
{
    (void)fd; (void)level; (void)name; (void)value; (void)len;
    return 0;
}

static ssize_t rtp_receive(int fd, void *target, size_t cap, int flags,
                           struct sockaddr *addr, socklen_t *len)
{
    (void)flags;
    uint64_t event;
    if (read(fd, &event, sizeof event) != sizeof event || cap < 200) return -1;
    struct sockaddr_in6 peer = { .sin6_family = AF_INET6,
        .sin6_addr = IN6ADDR_LOOPBACK_INIT, .sin6_port = htons(49501) };
    if (!strcmp(packet_mode, "foreign-port")) peer.sin6_port = htons(49502);
    if (!strcmp(packet_mode, "foreign-host")) inet_pton(AF_INET6, "2001:db8::1", &peer.sin6_addr);
    memcpy(addr, &peer, sizeof peer);
    *len = sizeof peer;
    unsigned char *data = target;
    memset(data, 0, 200);
    data[0] = 0x80;
    data[1] = 33;
    data[12] = 0x47;
    data[13] = 0x40;
    data[15] = 0x10;
    data[18] = 1;
    data[19] = !strcmp(packet_mode, "audio") ? 0xc0 : 0xe0;
    return !strcmp(packet_mode, "truncated") ? 195 : 200;
}

#define socket rtp_socket
#define bind rtp_bind
#define setsockopt rtp_option
#define recvfrom rtp_receive
#include "handover.c"
#undef socket
#undef bind
#undef setsockopt
#undef recvfrom

static int journal_port(int port)
{
    printf("journal %d\n", port);
    return port == 49501 ? 0 : -1;
}

int main(int argc, char **argv)
{
    if (argc != 3) return 2;
    packet_mode = argv[2];
    if (!strcmp(argv[1], "restore")) return cluster_restore() ? 1 : 0;
    struct endpoint endpoint = { .dst = "ff14::2:4%lo", .port = 42800 };
    return cluster_park(&endpoint, 49501, journal_port) ? 1 : 0;
}
