locals {
  zones         = { for index, name in var.availability_zones : name => index }
  nat_zone_keys = local.production ? toset(var.availability_zones) : toset(slice(var.availability_zones, 0, 1))
}

resource "aws_vpc" "application" {
  cidr_block                       = var.network_cidr
  enable_dns_hostnames             = true
  enable_dns_support               = true
  assign_generated_ipv6_cidr_block = true
}

resource "aws_internet_gateway" "application" {
  vpc_id = aws_vpc.application.id
}

resource "aws_subnet" "ingress" {
  for_each                        = local.zones
  vpc_id                          = aws_vpc.application.id
  availability_zone               = each.key
  cidr_block                      = cidrsubnet(var.network_cidr, 3, each.value)
  ipv6_cidr_block                 = cidrsubnet(aws_vpc.application.ipv6_cidr_block, 8, each.value)
  assign_ipv6_address_on_creation = false
  map_public_ip_on_launch         = false
}

resource "aws_subnet" "workload" {
  for_each                = local.zones
  vpc_id                  = aws_vpc.application.id
  availability_zone       = each.key
  cidr_block              = cidrsubnet(var.network_cidr, 3, each.value + 2)
  map_public_ip_on_launch = false
}

resource "aws_subnet" "database" {
  for_each                = local.zones
  vpc_id                  = aws_vpc.application.id
  availability_zone       = each.key
  cidr_block              = cidrsubnet(var.network_cidr, 3, each.value + 4)
  map_public_ip_on_launch = false
}

resource "aws_route_table" "ingress" {
  vpc_id = aws_vpc.application.id
}

resource "aws_route" "ingress_ipv4" {
  route_table_id         = aws_route_table.ingress.id
  destination_cidr_block = "0.0.0.0/0"
  gateway_id             = aws_internet_gateway.application.id
}

resource "aws_route" "ingress_ipv6" {
  route_table_id              = aws_route_table.ingress.id
  destination_ipv6_cidr_block = "::/0"
  gateway_id                  = aws_internet_gateway.application.id
}

resource "aws_route_table_association" "ingress" {
  for_each       = aws_subnet.ingress
  subnet_id      = each.value.id
  route_table_id = aws_route_table.ingress.id
}

resource "aws_eip" "nat" {
  for_each = local.nat_zone_keys
  domain   = "vpc"
}

resource "aws_nat_gateway" "workload" {
  for_each      = local.nat_zone_keys
  allocation_id = aws_eip.nat[each.key].id
  subnet_id     = aws_subnet.ingress[each.key].id
  depends_on    = [aws_internet_gateway.application]
}

resource "aws_route_table" "workload" {
  for_each = local.zones
  vpc_id   = aws_vpc.application.id
}

resource "aws_route" "workload_egress" {
  for_each               = local.zones
  route_table_id         = aws_route_table.workload[each.key].id
  destination_cidr_block = "0.0.0.0/0"
  nat_gateway_id         = aws_nat_gateway.workload[local.production ? each.key : var.availability_zones[0]].id
}

resource "aws_route_table_association" "workload" {
  for_each       = aws_subnet.workload
  subnet_id      = each.value.id
  route_table_id = aws_route_table.workload[each.key].id
}

resource "aws_route_table" "database" {
  vpc_id = aws_vpc.application.id
}

resource "aws_route_table_association" "database" {
  for_each       = aws_subnet.database
  subnet_id      = each.value.id
  route_table_id = aws_route_table.database.id
}

resource "aws_security_group" "boundary" {
  for_each    = toset(["alb", "frontend", "backend", "migration", "database"])
  name        = "${local.name}-${each.value}"
  description = "Tayyar ${var.environment} ${each.value} boundary"
  vpc_id      = aws_vpc.application.id
}

resource "aws_vpc_security_group_ingress_rule" "public_ipv4" {
  for_each          = toset(["80", "443"])
  security_group_id = aws_security_group.boundary["alb"].id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = tonumber(each.value)
  to_port           = tonumber(each.value)
}

resource "aws_vpc_security_group_ingress_rule" "public_ipv6" {
  for_each          = toset(["80", "443"])
  security_group_id = aws_security_group.boundary["alb"].id
  cidr_ipv6         = "::/0"
  ip_protocol       = "tcp"
  from_port         = tonumber(each.value)
  to_port           = tonumber(each.value)
}

resource "aws_vpc_security_group_ingress_rule" "alb_to_service" {
  for_each                     = toset(["frontend", "backend"])
  security_group_id            = aws_security_group.boundary[each.value].id
  referenced_security_group_id = aws_security_group.boundary["alb"].id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
}

resource "aws_vpc_security_group_egress_rule" "alb_to_service" {
  for_each                     = toset(["frontend", "backend"])
  security_group_id            = aws_security_group.boundary["alb"].id
  referenced_security_group_id = aws_security_group.boundary[each.value].id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
}

resource "aws_vpc_security_group_ingress_rule" "postgres" {
  for_each                     = toset(["backend", "migration"])
  security_group_id            = aws_security_group.boundary["database"].id
  referenced_security_group_id = aws_security_group.boundary[each.value].id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

resource "aws_vpc_security_group_egress_rule" "postgres" {
  for_each                     = toset(["backend", "migration"])
  security_group_id            = aws_security_group.boundary[each.value].id
  referenced_security_group_id = aws_security_group.boundary["database"].id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}

resource "aws_vpc_security_group_egress_rule" "workload_https" {
  for_each          = toset(["frontend", "backend", "migration"])
  security_group_id = aws_security_group.boundary[each.value].id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}
