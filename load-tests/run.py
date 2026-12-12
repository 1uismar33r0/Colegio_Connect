"""Build, seed, measure and remove a fresh local Docker Compose project."""
import argparse
from datetime import date, datetime, timezone
import json
import os
from pathlib import Path
import secrets
import subprocess
import threading
import time
import uuid

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent


def output(args, **kwargs):
    return subprocess.check_output(args, text=True, **kwargs).strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--seed-only", action="store_true", help="verify the fixture and exit")
    parser.add_argument("--anchor", type=date.fromisoformat, default=datetime.now(timezone.utc).date())
    args = parser.parse_args()
    endpoint = output(["docker", "context", "inspect", "--format", "{{.Endpoints.docker.Host}}"])
    if os.environ.get("DOCKER_HOST") or not endpoint.startswith(("npipe://", "unix://")):
        raise SystemExit("A local Docker socket or named pipe is required")
    if not args.seed_only and args.anchor != datetime.now(timezone.utc).date():
        raise SystemExit("Use today's UTC anchor for a live-clock discovery measurement")

    project = "cc-load-" + uuid.uuid4().hex
    env = dict(os.environ, FIXTURE_PASSWORD=secrets.token_urlsafe(24))
    compose = ["docker", "compose", "--project-name", project, "--file", str(HERE / "compose.yaml")]
    revision = output(["git", "rev-parse", "HEAD"], cwd=ROOT)
    if output(["docker", "ps", "-aq", "--filter", "label=com.docker.compose.project=" + project]):
        raise SystemExit("Compose project already exists")
    wrapper = "mvnw.cmd" if os.name == "nt" else "mvnw"
    subprocess.run([str(ROOT / "backend" / wrapper), "-B", "-ntp", "-DskipTests", "clean", "package"],
                   cwd=ROOT / "backend", check=True)
    try:
        subprocess.run(compose + ["up", "-d", "--wait", "--wait-timeout", "270", "api"], env=env, check=True)
        psql = compose + ["exec", "-T", "db", "psql", "-XqAt", "-v", "ON_ERROR_STOP=1",
                          "-U", "postgres", "-d", "colegio_discovery_fixture"]
        seed = "\\getenv password POSTGRES_PASSWORD\n" + (HERE / "seed.sql").read_text()
        output(psql + ["-v", "anchor=" + args.anchor.isoformat()], input=seed, env=env)
        psql += ["-v", "anchor=" + args.anchor.isoformat()]
        counts = json.loads(output(psql, input=(HERE / "integrity.sql").read_text(), env=env))
        if ([counts[k] for k in ("users","organizations","listings","ineligiblePublishers")] != [1000,50,5000,0]
                or counts["discoverable"] < 1000 or len(counts["categories"]) != 6
                or len(counts["states"]) != 7 or len(counts["sources"]) != 3):
            raise RuntimeError("Dataset integrity failed: " + json.dumps(counts))
        print(json.dumps(counts), flush=True)
        if args.seed_only:
            repeat = subprocess.run(psql, input=seed, env=env, capture_output=True, text=True)
            if repeat.returncode == 0 or "empty, explicitly marked disposable" not in repeat.stderr:
                raise RuntimeError("Populated database guard did not reject a second seed")
            print("Verified populated fixture refusal")
            return

        containers = {output(compose + ["ps","-q",service], env=env)[:12]: service for service in ("api","db")}
        report = {"revision": revision, "anchor": str(args.anchor), "dataset": counts,
                  "docker": output(["docker","version","--format","{{.Server.Version}}"]),
                  "engine": json.loads(output(["docker","info","--format",'{"cpus":{{.NCPU}},"memoryBytes":{{.MemTotal}}}'])),
                  "images": {}, "resources": []}
        for service, image in zip(("api","db","k6"), ("eclipse-temurin:25-jdk-alpine","postgres:18.6","grafana/k6:1.4.2")):
            exists = subprocess.run(["docker", "image", "inspect", image], capture_output=True)
            if exists.returncode:
                subprocess.run(["docker", "pull", image], check=True)
            report["images"][service] = output(["docker","image","inspect","--format","{{.Id}}",image])

        ready = threading.Event()
        done = threading.Event()
        errors = []

        def sample():
            ready.wait()
            start = time.monotonic()
            while not done.is_set():
                try:
                    stats = output(["docker","stats","--no-stream","--format","{{json .}}",*containers])
                    for line in stats.splitlines():
                        row = json.loads(line)
                        report["resources"].append({"seconds":round(time.monotonic()-start,1),
                            "service":containers[row["ID"][:12]], "cpuPercent":float(row["CPUPerc"].rstrip("%")),
                            "memory":row["MemUsage"]})
                except Exception as error:
                    errors.append(str(error))
                    return
                done.wait(3)

        sampler = threading.Thread(target=sample)
        sampler.start()
        try:
            with subprocess.Popen(compose + ["run","--rm","--no-deps","-T","k6","run","--quiet","/work/discovery.js"],
                                  env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True) as proc:
                for line in proc.stdout:
                    if "WORKLOAD_READY" in line:
                        report["startedUtc"] = datetime.now(timezone.utc).isoformat()
                        ready.set()
                    if line.startswith("DISCOVERY_RESULT "):
                        report["discovery"] = json.loads(line.split(" ",1)[1])
                    if "level=error" in line:
                        print(line.strip())
                status = proc.wait()
        finally:
            done.set()
            ready.set()
            sampler.join()
        report["k6ExitCode"] = status
        report["samplingErrors"] = errors
        destination = ROOT / "docs" / "results" / (project + ".json")
        destination.parent.mkdir(exist_ok=True)
        destination.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(destination, flush=True)
        if status or errors or not report["resources"] or "discovery" not in report:
            raise SystemExit("Workload or sampling failed; see the result file")
        print(json.dumps(report["discovery"]))
    finally:
        subprocess.run(compose + ["down","--volumes","--remove-orphans"], env=env, check=True)


if __name__ == "__main__":
    main()
