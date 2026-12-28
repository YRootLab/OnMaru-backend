import time
from tempfile import TemporaryDirectory
from redislite import Redis
from redis import Redis as Client
with TemporaryDirectory() as tmp:
    server=Redis(tmp+'/bench.rdb')
    try:
        peer=Client(unix_socket_path=server.socket_file)
        with peer.pubsub() as sub:
            sub.subscribe('plan:test')
            assert sub.get_message(timeout=2)['type']=='subscribe'
            times=[]
            for i in range(1000):
                t=time.perf_counter()
                assert server.publish('plan:test',str(i))==1
                assert sub.get_message(timeout=2)['data']==str(i).encode()
                times.append(1000*(time.perf_counter()-t))
            print('redis 1000 p50 p95',sorted(times)[499],sorted(times)[949],flush=True)
    finally:
        server.shutdown()
