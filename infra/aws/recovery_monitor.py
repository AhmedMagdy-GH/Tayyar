from datetime import UTC, datetime
import os

import boto3


rds = boto3.client("rds")
cloudwatch = boto3.client("cloudwatch")


def handler(_event, _context):
    identifier = os.environ["DATABASE_INSTANCE"]
    database = rds.describe_db_instances(DBInstanceIdentifier=identifier)["DBInstances"][0]
    latest = database.get("LatestRestorableTime")
    if latest is None:
        raise RuntimeError("RDS has no latest restorable timestamp")

    age = max(0, (datetime.now(UTC) - latest).total_seconds())
    cloudwatch.put_metric_data(
        Namespace=os.environ["METRIC_NAMESPACE"],
        MetricData=[{
            "MetricName": "LatestRestorableAge",
            "Dimensions": [{"Name": "DBInstanceIdentifier", "Value": identifier}],
            "Value": age,
            "Unit": "Seconds",
        }],
    )
