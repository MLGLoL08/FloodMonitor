"""FloodMonitor CLI. Generate bindings with ./gradlew generatePython."""

import argparse
import asyncio
import math
import sys
from pathlib import Path

import grpc
from google.protobuf.timestamp_pb2 import Timestamp

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "build/generated/python"))
import flood_monitor_pb2 as pb
from flood_monitor_pb2_grpc import FloodMonitorServiceStub


def instant(value):
    timestamp = Timestamp()
    try:
        timestamp.FromJsonString(value)
    except (ValueError, OverflowError) as error:
        raise argparse.ArgumentTypeError("Zeitpunkt mit Zeitzone erwartet, z. B. 2026-05-01T10:00:00Z") from error
    return timestamp


def seconds(value):
    result = float(value)
    if not math.isfinite(result) or result <= 0:
        raise argparse.ArgumentTypeError("Zeitlimit muss positiv und endlich sein")
    return result


def arguments():
    parser = argparse.ArgumentParser(description="FloodMonitor über gRPC")
    parser.add_argument("--target", default="127.0.0.1:9090", help="Host:Port")
    parser.add_argument("--timeout", type=seconds, default=5, help="Sekunden pro Einzelabfrage")
    commands = parser.add_subparsers(dest="command", required=True)
    stations = commands.add_parser("stations", help="Stationen auflisten")
    stations.add_argument("--active", choices=["true", "false"])
    for command, help_text in [("station", "Stammdaten"), ("latest", "Letzte gespeicherte Messung")]:
        commands.add_parser(command, help=help_text).add_argument("ids", nargs="+")
    history = commands.add_parser("history", help="Messhistorie")
    history.add_argument("id")
    history.add_argument("--from", type=instant, dest="start")
    history.add_argument("--to", type=instant)
    history.add_argument("--limit", type=int)
    alerts = commands.add_parser("alerts", help="Aktuelle Warnungen")
    live = commands.add_parser("live", help="Neue Messwerte bis Strg+C oder zum Zeitlimit")
    live.add_argument("id")
    live.add_argument("--deadline", type=seconds, help="Streamdauer in Sekunden")
    live.add_argument("--count", type=int, help="Nach dieser Anzahl das Abo beenden")
    for command in [stations, alerts]:
        command.add_argument("--river")
    for command in [stations, history, alerts, live]:
        command.add_argument("--warning", type=str.upper, choices=["NORMAL", "WARNING", "CRITICAL", "UNKNOWN"])
    args = parser.parse_args()
    if args.command == "live" and args.count is not None and args.count < 1:
        parser.error("--count muss positiv sein")
    return args


def show_station(value):
    active = "aktiv" if value.is_active else "inaktiv"
    print(f"{value.id}  {value.name}  {value.river}  {active}  "
          f"({value.location.latitude}, {value.location.longitude})  "
          f"Normal/Warnung/Kritisch {value.normal_water_level:g}/"
          f"{value.warning_water_level:g}/{value.critical_water_level:g} cm")


def show_measurement(value):
    status = pb.StationStatus.Name(value.status).removeprefix("STATION_STATUS_")
    warning = pb.WarningLevel.Name(value.warning_level).removeprefix("WARNING_LEVEL_")
    print(f"{value.station_id}  {value.timestamp.ToJsonString()}  {value.water_level:g} cm  "
          f"{value.flow_rate:g} m³/s  {value.rainfall:g} mm/h  {value.temperature:g} °C  "
          f"Akku {value.battery_level}%  {status}  {warning}", flush=True)


def unary(stub, args, warning):
    if args.command == "station":
        for station_id in args.ids:
            show_station(stub.GetStation(pb.GetStationRequest(station_id=station_id), timeout=args.timeout))
        return
    if args.command == "latest":
        for station_id in args.ids:
            request = pb.GetLatestMeasurementRequest(station_id=station_id)
            show_measurement(stub.GetLatestMeasurement(request, timeout=args.timeout))
        return
    if args.command == "stations":
        active = None if args.active is None else args.active == "true"
        request = pb.ListStationsRequest(river=args.river, is_active=active, warning_level=warning)
        rows = stub.ListStations(request, timeout=args.timeout).stations
    elif args.command == "history":
        request = pb.ListMeasurementsRequest(station_id=args.id, to=args.to, limit=args.limit,
                                             warning_level=warning, **{"from": args.start})
        rows = stub.ListMeasurements(request, timeout=args.timeout).measurements
    else:
        request = pb.ListAlertsRequest(river=args.river, warning_level=warning)
        rows = stub.ListAlerts(request, timeout=args.timeout).alerts
    if not rows:
        print("Keine Treffer.")
    for row in rows:
        if args.command == "stations":
            show_station(row)
        else:
            show_measurement(row)


async def subscribe(args, warning):
    async with grpc.aio.insecure_channel(args.target) as channel:
        stub = FloodMonitorServiceStub(channel)
        request = pb.SubscribeMeasurementsRequest(station_id=args.id, warning_level=warning)
        call = stub.SubscribeMeasurements(request, timeout=args.deadline)
        count = 0
        try:
            async for measurement in call:
                show_measurement(measurement)
                count += 1
                if count == args.count:
                    break
        finally:
            call.cancel()


def main():
    args = arguments()
    warning = pb.WarningLevel.Value("WARNING_LEVEL_" + args.warning) if getattr(args, "warning", None) else None
    try:
        if args.command == "live":
            asyncio.run(subscribe(args, warning))
        else:
            with grpc.insecure_channel(args.target) as channel:
                unary(FloodMonitorServiceStub(channel), args, warning)
    except grpc.RpcError as error:
        messages = {
            grpc.StatusCode.UNAVAILABLE: f"Server {args.target} nicht erreichbar.",
            grpc.StatusCode.DEADLINE_EXCEEDED: "Zeitlimit für den Aufruf überschritten.",
            grpc.StatusCode.CANCELLED: "Aufruf abgebrochen.",
        }
        print(f"{error.code().name} – {messages.get(error.code(), error.details())}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("Aufruf abgebrochen.", file=sys.stderr)
        return 130
    return 0


if __name__ == "__main__":
    sys.exit(main())
